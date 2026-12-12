package com.aoclinic.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.aoclinic.domain.DentalChartCategory

typealias ProcedureCategory = DentalChartCategory

data class CategoryColors(val light: Color, val dark: Color)

@Composable
fun categoryColors(category: ProcedureCategory): CategoryColors {
    return when (category) {
        ProcedureCategory.RESTORATIVE -> CategoryColors(Color(0xFF047857), Color(0xFF34D399))
        ProcedureCategory.ENDODONTIC -> CategoryColors(Color(0xFF0369A1), Color(0xFF38BDF8))
        ProcedureCategory.PROSTHODONTIC -> CategoryColors(Color(0xFFB45309), Color(0xFFFBBF24))
        ProcedureCategory.SURGICAL -> CategoryColors(Color(0xFFB91C1C), Color(0xFFF87171))
        ProcedureCategory.PERIODONTAL -> CategoryColors(Color(0xFFBE185D), Color(0xFFF472B6))
        ProcedureCategory.APPLIANCE -> CategoryColors(Color(0xFF6D28D9), Color(0xFFA78BFA))
        ProcedureCategory.GENERIC -> CategoryColors(Color(0xFF475569), Color(0xFF94A3B8))
    }
}

@Composable
fun ProcedureCategory.resolvedColor(): Color {
    val colors = categoryColors(this)
    return if (isSystemInDarkTheme()) colors.dark else colors.light
}
