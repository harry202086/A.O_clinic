package com.aoclinic.ui.theme

import androidx.compose.ui.graphics.Color
import com.aoclinic.domain.DentalChartCategory
import com.aoclinic.domain.ProcedureType

fun getProcedureColorForType(type: ProcedureType?): Color {
    return when (type) {
        ProcedureType.FILLING -> Color(0xFF38BDF8)
        ProcedureType.RCT, ProcedureType.ENDO_REtreatment -> Color(0xFF6366F1)
        ProcedureType.EXTRACTION -> Color(0xFF475569)
        ProcedureType.CROWN, ProcedureType.BRIDGE,
        ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY, ProcedureType.ENDOCROWN, ProcedureType.BITE_RAISING -> Color(0xFFF59E0B)
        ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX, ProcedureType.TMJ_THERAPY, ProcedureType.OCCLUSAL_SPLINT -> Color(0xFF8B5CF6)
        else -> Color(0xFF0EA5E9)
    }
}

fun DentalChartCategory.getChartColors(): Pair<Color, Color> = when (this) {
    DentalChartCategory.RESTORATIVE -> Color(0xFF00E5A0).copy(alpha = 0.2f) to Color(0xFF00E5A0).copy(alpha = 0.4f)
    DentalChartCategory.ENDODONTIC -> Color(0xFF38BDF8).copy(alpha = 0.2f) to Color(0xFF38BDF8).copy(alpha = 0.4f)
    DentalChartCategory.PROSTHODONTIC -> Color(0xFFFBBF24).copy(alpha = 0.2f) to Color(0xFFFBBF24).copy(alpha = 0.4f)
    DentalChartCategory.SURGICAL -> Color(0xFFFF4D6D).copy(alpha = 0.1f) to Color(0xFFFF4D6D).copy(alpha = 0.3f)
    DentalChartCategory.PERIODONTAL -> Color(0xFF10B981).copy(alpha = 0.2f) to Color(0xFF10B981).copy(alpha = 0.4f)
    DentalChartCategory.APPLIANCE -> Color(0xFF8B5CF6).copy(alpha = 0.2f) to Color(0xFF8B5CF6).copy(alpha = 0.4f)
    DentalChartCategory.GENERIC -> Color(0xFF0EA5E9).copy(alpha = 0.2f) to Color(0xFF0EA5E9).copy(alpha = 0.4f)
}
