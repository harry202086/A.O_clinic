package com.aoclinic.ui.screens.patient

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientAllergyEntity
import com.aoclinic.data.db.PatientConditionEntity
import com.aoclinic.domain.PatientLongitudinalSummary
import com.aoclinic.domain.isMedicationCurrent
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.util.Locale

@Composable
fun PatientLongitudinalSummaryCard(
    summary: PatientLongitudinalSummary,
    canEdit: Boolean,
    available: Boolean = true,
    onAddAllergy: () -> Unit,
    onAddMedication: () -> Unit,
    onAddCondition: () -> Unit,
    onAddRisk: () -> Unit,
    onAddSurgery: () -> Unit,
    onVerifyAllergy: ((String) -> Unit)? = null,
    onRefuteAllergy: ((String) -> Unit)? = null,
    onDeactivateAllergy: ((String) -> Unit)? = null,
    onReactivateAllergy: ((String) -> Unit)? = null,
    onEditAllergy: ((PatientAllergyEntity) -> Unit)? = null,
    onVerifyCondition: ((String) -> Unit)? = null,
    onRefuteCondition: ((String) -> Unit)? = null,
    onResolveCondition: ((String) -> Unit)? = null,
    onInactivateCondition: ((String) -> Unit)? = null,
    onReactivateCondition: ((String) -> Unit)? = null,
    onEditCondition: ((PatientConditionEntity) -> Unit)? = null
) {
    var expanded by remember { mutableStateOf(true) }
    val strings = LocalStrings.current
    val medHistL = strings.medicalHistoryGroup
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)

    val totalAllergies = summary.allergies.filter { !it.isDeleted }
    val activeAllergies = totalAllergies.filter { it.lifecycleState == "ACTIVE" }
    val hiddenAllergies = totalAllergies.size - activeAllergies.size

    val totalMeds = summary.medications.filter { !it.isDeleted }
    val activeMeds = totalMeds.filter { isMedicationCurrent(it) }
    val hiddenMeds = totalMeds.size - activeMeds.size

    val totalConditions = summary.conditions.filter { !it.isDeleted }
    val activeConditions = totalConditions.filter { it.clinicalStatus == "ACTIVE" }
    val hiddenConditions = totalConditions.size - activeConditions.size

    val totalRisks = summary.risks.filter { !it.isDeleted }
    val activeRisks = totalRisks.filter { it.clinicalStatus == "ACTIVE" && !it.isSuppressed }
    val hiddenRisks = totalRisks.size - activeRisks.size

    val totalSurgs = summary.surgicalHistories.filter { !it.isDeleted }
    val activeSurgs = totalSurgs.filter { it.verificationStatus != "ENTERED_IN_ERROR" && it.verificationStatus != "ERROR" }
    val hiddenSurgs = totalSurgs.size - activeSurgs.size

    val cardTitle = medHistL.longitudinal_summary
    val allergiesTitle = medHistL.allergies_section
    val conditionsTitle = medHistL.conditions_section
    val medsTitle = medHistL.medications_section
    val risksTitle = medHistL.risks_and_alerts
    val surgsTitle = medHistL.surgical_history

    AOClinicCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.MedicalServices, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = cardTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.text
                    )
                    // Summary badge counts
                    val totalActive = activeAllergies.size + activeMeds.size + activeConditions.size + activeRisks.size + activeSurgs.size
                    if (totalActive > 0) {
                        StatusBadge(BadgeStyle.IN_PROGRESS, if (isArabic) "$totalActive نشط" else "$totalActive Active")
                    }
                }
                Icon(
                    if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    null,
                    tint = LocalAppColors.current.textMuted
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = LocalAppColors.current.outline)

                    // 1. ALLERGIES SECTION
                    LongitudinalDomainSection(
                        title = allergiesTitle,
                        items = activeAllergies,
                        hiddenCount = hiddenAllergies,
                        hiddenFormat = medHistL.older_records_hidden,
                        canEdit = canEdit,
                        available = available,
                        onAdd = onAddAllergy,
                        itemContent = { alg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = alg.allergen, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, fontSize = 13.sp)
                                        Surface(
                                            color = LocalAppColors.current.primary.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(text = alg.allergyType, color = LocalAppColors.current.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                        }
                                        Surface(
                                            color = LocalAppColors.current.warning.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(text = translateState(alg.severity, isArabic), color = LocalAppColors.current.warning, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (alg.reactionDescription.isNotBlank()) {
                                        Text(text = alg.reactionDescription, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (alg.verificationState == "UNVERIFIED") {
                                            StatusBadge(BadgeStyle.WARNING, translateState(alg.verificationState, isArabic))
                                        } else if (alg.verificationState == "CONFIRMED") {
                                            StatusBadge(BadgeStyle.DONE, translateState(alg.verificationState, isArabic))
                                        }
                                        if (alg.verificationState == "REFUTED" || alg.lifecycleState == "REFUTED") {
                                            StatusBadge(BadgeStyle.CANCELLED, translateState("REFUTED", isArabic))
                                        }
                                        StatusBadge(if (alg.lifecycleState == "ACTIVE") BadgeStyle.IN_PROGRESS else BadgeStyle.DONE, translateState(alg.lifecycleState, isArabic))
                                    }
                                    if (canEdit) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (alg.verificationState != "CONFIRMED" && alg.verificationState != "REFUTED" && onVerifyAllergy != null) {
                                                TextButton(onClick = { onVerifyAllergy(alg.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(if (isArabic) "تأكيد" else "Verify", fontSize = 10.sp, color = LocalAppColors.current.success)
                                                }
                                            }
                                            if (alg.verificationState != "REFUTED" && onRefuteAllergy != null) {
                                                TextButton(onClick = { onRefuteAllergy(alg.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(if (isArabic) "رفض" else "Refute", fontSize = 10.sp, color = LocalAppColors.current.danger)
                                                }
                                            }
                                            if (alg.lifecycleState == "ACTIVE" && onDeactivateAllergy != null) {
                                                TextButton(onClick = { onDeactivateAllergy(alg.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(if (isArabic) "إيقاف" else "Inactivate", fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                                                }
                                            } else if (alg.lifecycleState != "ACTIVE" && onReactivateAllergy != null) {
                                                TextButton(onClick = { onReactivateAllergy(alg.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(medHistL.reactivate, fontSize = 10.sp, color = LocalAppColors.current.primary)
                                                }
                                            }
                                            if (onEditAllergy != null) {
                                                TextButton(onClick = { onEditAllergy(alg) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(if (isArabic) "تعديل" else "Edit", fontSize = 10.sp, color = LocalAppColors.current.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    )

                    // 2. MEDICATIONS SECTION
                    LongitudinalDomainSection(
                        title = medsTitle,
                        items = activeMeds,
                        hiddenCount = hiddenMeds,
                        hiddenFormat = medHistL.older_records_hidden,
                        canEdit = canEdit,
                        available = available,
                        onAdd = onAddMedication,
                        itemContent = { med ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = med.medicationName, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, fontSize = 13.sp)
                                    val details = listOf(med.dose, med.unit, med.frequency).filter { it.isNotBlank() }.joinToString(" ")
                                    if (details.isNotBlank()) {
                                        Text(text = details, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (med.verificationState == "UNVERIFIED") {
                                        StatusBadge(BadgeStyle.WARNING, translateState(med.verificationState, isArabic))
                                    }
                                    if (med.verificationState == "REFUTED") {
                                        StatusBadge(BadgeStyle.CANCELLED, translateState(med.verificationState, isArabic))
                                    }
                                    StatusBadge(if (isMedicationCurrent(med)) BadgeStyle.IN_PROGRESS else BadgeStyle.DONE, translateState(med.status, isArabic))
                                }
                            }
                        }
                    )

                    // 3. CONDITIONS SECTION
                    LongitudinalDomainSection(
                        title = conditionsTitle,
                        items = activeConditions,
                        hiddenCount = hiddenConditions,
                        hiddenFormat = medHistL.older_records_hidden,
                        canEdit = canEdit,
                        available = available,
                        onAdd = onAddCondition,
                        itemContent = { cond ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = cond.conditionName, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, fontSize = 13.sp)
                                        Surface(
                                            color = LocalAppColors.current.warning.copy(alpha = 0.1f),
                                            shape = RoundedCornerShape(4.dp)
                                        ) {
                                            Text(text = translateState(cond.severity, isArabic), color = LocalAppColors.current.warning, fontSize = 9.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
                                        }
                                    }
                                    if (cond.notes.isNotBlank()) {
                                        Text(text = cond.notes, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (cond.verificationStatus == "UNVERIFIED" || cond.verificationStatus == "PROVISIONAL") {
                                            StatusBadge(BadgeStyle.WARNING, translateState(cond.verificationStatus, isArabic))
                                        } else if (cond.verificationStatus == "CONFIRMED") {
                                            StatusBadge(BadgeStyle.DONE, translateState(cond.verificationStatus, isArabic))
                                        }
                                        if (cond.verificationStatus == "REFUTED") {
                                            StatusBadge(BadgeStyle.CANCELLED, translateState(cond.verificationStatus, isArabic))
                                        }
                                        StatusBadge(if (cond.clinicalStatus == "ACTIVE") BadgeStyle.IN_PROGRESS else BadgeStyle.DONE, translateState(cond.clinicalStatus, isArabic))
                                    }
                                    if (canEdit) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (cond.verificationStatus != "CONFIRMED" && cond.verificationStatus != "REFUTED" && onVerifyCondition != null) {
                                                TextButton(onClick = { onVerifyCondition(cond.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(if (isArabic) "تأكيد" else "Verify", fontSize = 10.sp, color = LocalAppColors.current.success)
                                                }
                                            }
                                            if (cond.verificationStatus != "REFUTED" && onRefuteCondition != null) {
                                                TextButton(onClick = { onRefuteCondition(cond.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(if (isArabic) "رفض" else "Refute", fontSize = 10.sp, color = LocalAppColors.current.danger)
                                                }
                                            }
                                            if (cond.clinicalStatus == "ACTIVE") {
                                                if (onResolveCondition != null) {
                                                    TextButton(onClick = { onResolveCondition(cond.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                        Text(if (isArabic) "شفاء" else "Resolve", fontSize = 10.sp, color = LocalAppColors.current.success)
                                                    }
                                                }
                                                if (onInactivateCondition != null) {
                                                    TextButton(onClick = { onInactivateCondition(cond.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                        Text(if (isArabic) "إيقاف" else "Inactivate", fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                                                    }
                                                }
                                            } else {
                                                if (onReactivateCondition != null) {
                                                    TextButton(onClick = { onReactivateCondition(cond.id) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                        Text(medHistL.reactivate, fontSize = 10.sp, color = LocalAppColors.current.primary)
                                                    }
                                                }
                                            }
                                            if (onEditCondition != null) {
                                                TextButton(onClick = { onEditCondition(cond) }, contentPadding = PaddingValues(4.dp), modifier = Modifier.height(24.dp)) {
                                                    Text(if (isArabic) "تعديل" else "Edit", fontSize = 10.sp, color = LocalAppColors.current.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    )

                    // 4. RISKS & DERIVED ALERTS SECTION (Render risk.notes for non-SYSTEM_DERIVED rows, suppress machine-generated notes)
                    LongitudinalDomainSection(
                        title = risksTitle,
                        items = activeRisks,
                        hiddenCount = hiddenRisks,
                        hiddenFormat = medHistL.older_records_hidden,
                        canEdit = canEdit,
                        available = available,
                        onAdd = onAddRisk,
                        itemContent = { risk ->
                            val isMachineNotes = risk.provenanceSource == "SYSTEM_DERIVED" || risk.notes.startsWith("Automatically derived")
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = risk.riskName, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, fontSize = 13.sp)
                                    if (risk.provenanceSource != "SYSTEM_DERIVED" && risk.notes.isNotBlank() && !isMachineNotes) {
                                        Text(text = risk.notes, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (risk.verificationStatus == "REFUTED") {
                                        StatusBadge(BadgeStyle.CANCELLED, translateState(risk.verificationStatus, isArabic))
                                    } else if (risk.isSuppressed) {
                                        StatusBadge(BadgeStyle.DEBT, medHistL.suppressed)
                                    } else {
                                        StatusBadge(if (risk.severity == "SEVERE") BadgeStyle.DEBT else BadgeStyle.WARNING, translateState(risk.severity, isArabic))
                                    }
                                }
                            }
                        }
                    )

                    // 5. SURGICAL HISTORY SECTION
                    LongitudinalDomainSection(
                        title = surgsTitle,
                        items = activeSurgs,
                        hiddenCount = hiddenSurgs,
                        hiddenFormat = medHistL.older_records_hidden,
                        canEdit = canEdit,
                        available = available,
                        onAdd = onAddSurgery,
                        itemContent = { surg ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = surg.procedureName, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text, fontSize = 13.sp)
                                    val ageDesc = when {
                                        surg.ageAtEvent != null -> if (isArabic) "السن وقت الجراحة: ${surg.ageAtEvent} سنة" else "Age at event: ${surg.ageAtEvent}y"
                                        surg.ageRangeStart != null && surg.ageRangeEnd != null -> if (isArabic) "الفئة العمرية: ${surg.ageRangeStart}-${surg.ageRangeEnd} سنة" else "Age range: ${surg.ageRangeStart}-${surg.ageRangeEnd}y"
                                        surg.eventYear != null -> if (isArabic) "السنة: ${surg.eventYear}" else "Year: ${surg.eventYear}"
                                        else -> surg.datePrecision
                                    }
                                    Text(text = ageDesc, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                                }
                                if (surg.verificationStatus == "CONFIRMED") {
                                    StatusBadge(BadgeStyle.DONE, translateState(surg.verificationStatus, isArabic))
                                } else if (surg.verificationStatus == "REFUTED") {
                                    StatusBadge(BadgeStyle.CANCELLED, translateState(surg.verificationStatus, isArabic))
                                } else {
                                    StatusBadge(BadgeStyle.WARNING, translateState(surg.verificationStatus, isArabic))
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

private fun translateState(state: String, isArabic: Boolean): String {
    return when (state.uppercase()) {
        "ACTIVE" -> if (isArabic) "نشط" else "Active"
        "INACTIVE" -> if (isArabic) "غير نشط" else "Inactive"
        "REFUTED" -> if (isArabic) "مرفوض" else "Refuted"
        "RESOLVED" -> if (isArabic) "تم الشفاء" else "Resolved"
        "MITIGATED" -> if (isArabic) "مخفف" else "Mitigated"
        "CLEARED" -> if (isArabic) "مستبعد" else "Cleared"
        "UNVERIFIED" -> if (isArabic) "غير مؤكد" else "Unverified"
        "CONFIRMED" -> if (isArabic) "مؤكد" else "Confirmed"
        "PROVISIONAL" -> if (isArabic) "مبدئي" else "Provisional"
        "ENTERED_IN_ERROR", "ERROR" -> if (isArabic) "خطأ في الإدخال" else "In Error"
        "STOPPED" -> if (isArabic) "متوقف" else "Stopped"
        "COMPLETED" -> if (isArabic) "مكتمل" else "Completed"
        "ON_HOLD" -> if (isArabic) "معلق" else "On Hold"
        "SEVERE" -> if (isArabic) "شديد" else "Severe"
        "MODERATE" -> if (isArabic) "متوسط" else "Moderate"
        "MILD" -> if (isArabic) "خفيف" else "Mild"
        else -> state
    }
}

@Composable
fun <T> LongitudinalDomainSection(
    title: String,
    items: List<T>,
    hiddenCount: Int = 0,
    hiddenFormat: String,
    canEdit: Boolean,
    available: Boolean = true,
    onAdd: () -> Unit,
    itemContent: @Composable (T) -> Unit
) {
    val strings = LocalStrings.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(LocalAppColors.current.surfaceAlt)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$title (${items.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.primary
            )
            if (canEdit && available) {
                TextButton(
                    onClick = onAdd,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp), tint = LocalAppColors.current.primary)
                    Spacer(Modifier.width(2.dp))
                    Text(strings.general.add, color = LocalAppColors.current.primary, fontSize = 11.sp)
                }
            }
        }

        if (items.isEmpty()) {
            Text(
                text = if (!available) (if (isArabic) "غير متاح لدورك" else "Not available for your role") else (if (isArabic) "لا توجد عناصر مسجلة" else "No recorded items"),
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted,
                fontSize = 11.sp
            )
        } else {
            items.take(4).forEach { item ->
                itemContent(item)
            }
            if (items.size > 4) {
                Text(
                    text = if (isArabic) "...و ${items.size - 4} عناصر أخرى" else "...and ${items.size - 4} more",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.textMuted,
                    fontSize = 10.sp
                )
            }
        }

        if (hiddenCount > 0) {
            Spacer(Modifier.height(2.dp))
            Text(
                text = String.format(Locale.getDefault(), hiddenFormat, hiddenCount),
                style = MaterialTheme.typography.bodySmall,
                color = LocalAppColors.current.textMuted,
                fontSize = 10.sp
            )
        }
    }
}
