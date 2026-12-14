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
import com.aoclinic.domain.*
import com.aoclinic.system.CommunicationManager
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun SmartRiskBannerBar(
    summary: PatientLongitudinalSummary,
    patientName: String = "",
    patientPhone: String = "",
    modifier: Modifier = Modifier
) {
    val evaluator = remember { DeterministicRiskEvaluator() }
    val evalResults = remember(summary) {
        evaluator.evaluate(
            conditions = summary.conditions.filter { it.clinicalStatus == "ACTIVE" },
            medications = summary.medications.filter { isMedicationCurrent(it) },
            allergies = summary.allergies.filter { it.lifecycleState == "ACTIVE" }
        )
    }

    val activeRisksFromDb = remember(summary.risks) {
        summary.risks.filter { it.clinicalStatus == "ACTIVE" && !it.isDeleted && !it.isSuppressed }
    }

    if (evalResults.isEmpty() && activeRisksFromDb.isEmpty()) {
        return
    }

    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val commManager = remember(context) { CommunicationManager(context) }
    val strings = LocalStrings.current
    val medHistL = strings.medicalHistoryGroup
    val isArabic = (strings == ArabicStrings) || (strings.save == "حفظ")

    val primaryEval = evalResults.firstOrNull()
    val primaryRisk = activeRisksFromDb.firstOrNull()

    val primaryAlertText = primaryEval?.first?.riskName
        ?: primaryRisk?.riskName
        ?: if (isArabic) "تنبيه مخاطر صحية" else "Medical Risk Alert"

    val forbiddenSummary = primaryEval?.first?.let { rule ->
        when (rule.ruleId) {
            "RULE_BLEEDING_ANTICOAGULANT" -> if (isArabic) "أدوية السيولة · تجنب الأسبيرين والكتافلام" else "Anticoagulants · Avoid aspirin & NSAIDs"
            "RULE_PENICILLIN_ALLERGY" -> if (isArabic) "ممنوع الأوجمنتين والهيبايوتك" else "Forbidden: Augmentin & Hibiotic"
            "RULE_UNCONTROLLED_DIABETES" -> if (isArabic) "سكري غير مضبوط · خطورة التئام الجروح" else "Uncontrolled diabetes · Wound healing risk"
            "RULE_HYPERTENSION_CARDIAC" -> if (isArabic) "ضغط / قلب · تجنب أدرينالين عالي" else "Hypertension/Cardiac · Avoid high epinephrine"
            "RULE_PREGNANCY_SAFETY" -> if (isArabic) "حمل · أدوية آمنة فقط وتجنب الأشعة" else "Pregnancy · Safe meds only & avoid X-rays"
            "RULE_HEPATITIS_LIVER" -> if (isArabic) "كبد / فيروس C · ضبط الجرعات" else "Liver / Hepatitis C · Adjust doses"
            else -> rule.riskName
        }
    } ?: primaryRisk?.notes?.takeIf { it.isNotBlank() } ?: (if (isArabic) "مخاطر صحية تتطلب الحذر" else "Health risks requiring caution")

    val adviceText = primaryEval?.first?.let { rule ->
        when (rule.ruleId) {
            "RULE_BLEEDING_ANTICOAGULANT" -> if (isArabic) "مريض سيولة: استخدم بنج Scandonest بدون أدرينالين، تجنب الأسبيرين والكتافلام." else "Anticoagulant: Use Scandonest without epinephrine, avoid aspirin & NSAIDs."
            "RULE_PENICILLIN_ALLERGY" -> if (isArabic) "حساسية بنسلين: ممنوع الأوجمنتين! البديل الآمن: Dalacin C (Clindamycin) أو Spiramycine." else "Penicillin allergy: Augmentin forbidden! Safe alternative: Dalacin C (Clindamycin) or Spiramycine."
            "RULE_UNCONTROLLED_DIABETES" -> if (isArabic) "مريض سكر: بطء التئام الجروح، يوصى بوقاية بمضاد حيوي واستخدام بنج Scandonest." else "Diabetes: Delayed wound healing, antibiotic prophylaxis and Scandonest recommended."
            "RULE_HYPERTENSION_CARDIAC" -> if (isArabic) "ضغط / قلب: تجنب تخدير بأدرينالين عالي، استخدم Scandonest بدون أدرينالين." else "Hypertension/Cardiac: Avoid high epinephrine, use Scandonest without epinephrine."
            "RULE_PREGNANCY_SAFETY" -> if (isArabic) "مريضة حامل: أدوية آمنة فقط (Paracetamol / Amoxicillin)، تجنب الكتافلام." else "Pregnancy: Safe meds only (Paracetamol / Amoxicillin), avoid NSAIDs."
            "RULE_HEPATITIS_LIVER" -> if (isArabic) "كبد / فيروس C: ضبط جرعات الباراسيتامول والتخدير المحلي." else "Liver / Hepatitis C: Adjust paracetamol and local anesthesia doses."
            else -> null
        }
    } ?: primaryRisk?.notes?.takeIf { it.isNotBlank() }?.let { notes ->
        "${primaryRisk?.riskName}: $notes"
    }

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
                // Top Row (Clickable for expanding remaining details)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { expanded = !expanded },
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
                                text = primaryAlertText,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.text
                            )
                            Text(
                                text = forbiddenSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.textMuted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Chevron only if there are additional items or details to expand
                    if (evalResults.size > 1 || activeRisksFromDb.size > 1) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            tint = LocalAppColors.current.textMuted
                        )
                    }
                }

                // Safe Alternative Box (Always visible as part of the card when it first appears)
                if (!adviceText.isNullOrBlank()) {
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
                                text = medHistL.safe_alternative,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFC62828)
                            )
                            Text(
                                text = adviceText,
                                color = Color(0xFFB71C1C),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 16.sp
                            )
                        }
                    }
                }

                // Expanded Additional Details Section (if more than 1 risk)
                if (evalResults.size > 1 || activeRisksFromDb.size > 1) {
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

                            evalResults.drop(1).forEach { (rule, eval) ->
                                val secondaryAdvice = when (rule.ruleId) {
                                    "RULE_BLEEDING_ANTICOAGULANT" -> if (isArabic) "مريض سيولة: استخدم بنج Scandonest بدون أدرينالين، تجنب الأسبيرين والكتافلام." else "Anticoagulant: Use Scandonest without epinephrine, avoid aspirin & NSAIDs."
                                    "RULE_PENICILLIN_ALLERGY" -> if (isArabic) "حساسية بنسلين: ممنوع الأوجمنتين! البديل الآمن: Dalacin C (Clindamycin) أو Spiramycine." else "Penicillin allergy: Augmentin forbidden! Safe alternative: Dalacin C (Clindamycin) or Spiramycine."
                                    "RULE_UNCONTROLLED_DIABETES" -> if (isArabic) "مريض سكر: بطء التئام الجروح، يوصى بوقاية بمضاد حيوي واستخدام بنج Scandonest." else "Diabetes: Delayed wound healing, antibiotic prophylaxis and Scandonest recommended."
                                    "RULE_HYPERTENSION_CARDIAC" -> if (isArabic) "ضغط / قلب: تجنب تخدير بأدرينالين عالي، استخدم Scandonest بدون أدرينالين." else "Hypertension/Cardiac: Avoid high epinephrine, use Scandonest without epinephrine."
                                    "RULE_PREGNANCY_SAFETY" -> if (isArabic) "مريضة حامل: أدوية آمنة فقط (Paracetamol / Amoxicillin)، تجنب الكتافلام." else "Pregnancy: Safe meds only (Paracetamol / Amoxicillin), avoid NSAIDs."
                                    "RULE_HEPATITIS_LIVER" -> if (isArabic) "كبد / فيروس C: ضبط جرعات الباراسيتامول والتخدير المحلي." else "Liver / Hepatitis C: Adjust paracetamol and local anesthesia doses."
                                    else -> rule.riskName
                                }
                                Surface(
                                    color = Color(0xFFFFEBEE),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(text = medHistL.safe_alternative, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                                        Text(text = secondaryAdvice, color = Color(0xFFB71C1C), fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
                                    }
                                }
                            }

                            activeRisksFromDb.drop(1).forEach { risk ->
                                Surface(
                                    color = Color(0xFFFFEBEE),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(text = medHistL.safe_alternative, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color(0xFFC62828))
                                        Text(text = "${risk.riskName}: ${risk.notes.ifBlank { if (isArabic) "انتبه أثناء التخدير والإجراءات الطبية / Exercise caution during local anesthesia and clinical procedures." else "Exercise caution during local anesthesia and clinical procedures / انتبه أثناء التخدير والإجراءات الطبية." }}", color = Color(0xFFB71C1C), fontSize = 12.sp, fontWeight = FontWeight.Bold, lineHeight = 16.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.3f))

                // Bottom Row: Two quiet text actions (Send to patient and Hide) using string resources
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sendText = medHistL.send_to_patient
                    val hideText = medHistL.hide

                    TextButton(
                        onClick = {
                            if (patientPhone.isNotBlank()) {
                                val msg = """
                                    Medical Clearance Request
                                    
                                    To the treating physician of patient: $patientName
                                    We inform you that the patient is preparing for dental treatment and request medical clearance.
                                    
                                    AO Clinic
                                """.trimIndent()
                                commManager.sendCustomMessage(patientPhone, msg)
                            }
                        },
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            text = sendText,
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
                            onClick = { expanded = false },
                            contentPadding = PaddingValues(0.dp)
                        ) {
                            Text(
                                text = hideText,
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
