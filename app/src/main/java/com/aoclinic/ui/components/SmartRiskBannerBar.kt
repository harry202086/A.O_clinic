package com.aoclinic.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientRiskEntity
import com.aoclinic.domain.*
import com.aoclinic.system.CommunicationManager
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.util.Locale

private data class BannerRiskItem(
    val title: String,
    val forbiddenLine: String,
    val safeAlternative: String?
)

@Composable
fun SmartRiskBannerBar(
    summary: PatientLongitudinalSummary,
    patientName: String = "",
    patientPhone: String = "",
    modifier: Modifier = Modifier
) {
    // Single display source: persisted active, unsuppressed risk rows
    val activeRisks = remember(summary.risks) {
        summary.risks.filter { !it.isDeleted && it.clinicalStatus == "ACTIVE" && !it.isSuppressed }
    }

    var isHiddenBySession by remember { mutableStateOf(false) }

    if (activeRisks.isEmpty() || isHiddenBySession) {
        return
    }

    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val commManager = remember(context) { CommunicationManager(context) }
    val strings = LocalStrings.current
    val medHistL = strings.medicalHistoryGroup
    val isArabic = (strings == ArabicStrings) || (strings.save == "حفظ")

    val bannerItems = remember(activeRisks, isArabic) {
        activeRisks.map { risk ->
            mapRiskToBannerItem(risk, isArabic, medHistL)
        }
    }

    val primaryItem = bannerItems.first()
    val count = bannerItems.size

    Card(
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface),
        border = BorderStroke(2.dp, Color(0xFFEF9A9A)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 8dp-wide red bar inset along the leading edge, rounded
            Box(
                modifier = Modifier
                    .width(8.dp)
                    .fillMaxHeight()
                    .padding(vertical = 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFD32F2F))
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Top Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = count > 1) { expanded = !expanded },
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        // 54dp circle filled with soft red tint holding bold "!" in red
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFFEBEE)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "!",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFD32F2F)
                            )
                        }

                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (count > 1) "${primaryItem.title} ($count)" else primaryItem.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.text
                            )
                            Text(
                                text = primaryItem.forbiddenLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.textMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    if (count > 1) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = LocalAppColors.current.textMuted
                        )
                    }
                }

                // Safe Alternative Box for Primary Item
                if (!primaryItem.safeAlternative.isNullOrBlank()) {
                    SafeAlternativeBox(
                        safeAlternativeText = primaryItem.safeAlternative,
                        label = medHistL.safe_alternative
                    )
                }

                // Expanded Additional Items Section (when count > 1)
                if (count > 1) {
                    AnimatedVisibility(
                        visible = expanded,
                        enter = expandVertically(),
                        exit = shrinkVertically()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))

                            bannerItems.drop(1).forEach { item ->
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = LocalAppColors.current.text
                                    )
                                    Text(
                                        text = item.forbiddenLine,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAppColors.current.textMuted,
                                        fontSize = 11.sp
                                    )
                                    if (!item.safeAlternative.isNullOrBlank()) {
                                        SafeAlternativeBox(
                                            safeAlternativeText = item.safeAlternative,
                                            label = medHistL.safe_alternative
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.3f))

                // Bottom Row: Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            if (patientPhone.isNotBlank()) {
                                val msg = String.format(Locale.getDefault(), medHistL.whatsapp_clearance_body, patientName)
                                commManager.sendCustomMessage(patientPhone, msg)
                            }
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = medHistL.send_to_patient,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD32F2F)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "|",
                            color = LocalAppColors.current.outline,
                            fontSize = 12.sp
                        )
                        TextButton(
                            onClick = { isHiddenBySession = true },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = medHistL.hide,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = LocalAppColors.current.textMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SafeAlternativeBox(
    safeAlternativeText: String,
    label: String
) {
    Surface(
        color = Color(0xFFFFEBEE),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFC62828)
            )
            Text(
                text = safeAlternativeText,
                color = Color(0xFFB71C1C),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 16.sp
            )
        }
    }
}

private fun mapRiskToBannerItem(risk: PatientRiskEntity, isArabic: Boolean, medHistL: MedicalHistoryStrings): BannerRiskItem {
    return when (risk.ruleId) {
        "RULE_BLEEDING_ANTICOAGULANT" -> BannerRiskItem(
            title = risk.riskName,
            forbiddenLine = if (isArabic) "أدوية السيولة · تجنب الأسبيرين والكتافلام" else "Anticoagulants · Avoid aspirin & NSAIDs",
            safeAlternative = if (isArabic) "استخدم بنج Scandonest بدون أدرينالين، وافحص INR قبل الجراحة." else "Use Scandonest without epinephrine, check INR before surgery."
        )
        "RULE_PENICILLIN_ALLERGY" -> BannerRiskItem(
            title = risk.riskName,
            forbiddenLine = if (isArabic) "ممنوع الأوجمنتين والهيبايوتك" else "Forbidden: Augmentin & Hibiotic",
            safeAlternative = if (isArabic) "Dalacin C (Clindamycin) أو Spiramycine." else "Dalacin C (Clindamycin) or Spiramycine."
        )
        "RULE_UNCONTROLLED_DIABETES" -> BannerRiskItem(
            title = risk.riskName,
            forbiddenLine = if (isArabic) "سكري غير مضبوط · خطورة التئام الجروح" else "Uncontrolled diabetes · Wound healing risk",
            safeAlternative = if (isArabic) "وقاية بمضاد حيوي واستخدام بنج Scandonest." else "Antibiotic prophylaxis and Scandonest."
        )
        "RULE_HYPERTENSION_CARDIAC" -> BannerRiskItem(
            title = risk.riskName,
            forbiddenLine = if (isArabic) "ضغط / قلب · تجنب أدرينالين عالي" else "Hypertension/Cardiac · Avoid high epinephrine",
            safeAlternative = if (isArabic) "Scandonest بدون أدرينالين." else "Scandonest without epinephrine."
        )
        "RULE_PREGNANCY_SAFETY" -> BannerRiskItem(
            title = risk.riskName,
            forbiddenLine = if (isArabic) "حمل · تجنب الكتافلام والأشعة" else "Pregnancy · Avoid NSAIDs & X-rays",
            safeAlternative = if (isArabic) "Category B (Paracetamol / Amoxicillin)." else "Category B (Paracetamol / Amoxicillin)."
        )
        "RULE_HEPATITIS_LIVER" -> BannerRiskItem(
            title = risk.riskName,
            forbiddenLine = if (isArabic) "كبد / فيروس C · ضبط الجرعات" else "Liver / Hepatitis C · Adjust doses",
            safeAlternative = if (isArabic) "ضبط جرعات الباراسيتامول والتخدير المحلي." else "Adjust paracetamol and local anesthesia doses."
        )
        else -> {
            val isMachineNotes = risk.provenanceSource == "SYSTEM_DERIVED" || risk.notes.startsWith("Automatically derived") || risk.ruleId != null
            BannerRiskItem(
                title = risk.riskName,
                forbiddenLine = if (!isMachineNotes && risk.notes.isNotBlank()) risk.notes else medHistL.health_risks_caution,
                safeAlternative = null
            )
        }
    }
}
