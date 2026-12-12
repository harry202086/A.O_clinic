package com.aoclinic.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.aoclinic.domain.DentalChartCategory
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun DentalChartCategory.getChartColors(): Pair<Color, Color> {
    val isDark = LocalAppColors.current.background.luminance() < 0.5f
    val palette = ClinicalPalette.categoryColors(this, isDark)
    val color = if (isDark) palette.dark else palette.light
    return color.copy(alpha = 0.25f) to color
}
