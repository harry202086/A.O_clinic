package com.aoclinic.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aoclinic.domain.DentalChartCategory

@Composable
fun DentalChartCategory.getChartColors(): Pair<Color, Color> {
    val palette = categoryColors(this)
    val color = if (isSystemInDarkTheme()) palette.dark else palette.light
    return color.copy(alpha = 0.25f) to color
}
