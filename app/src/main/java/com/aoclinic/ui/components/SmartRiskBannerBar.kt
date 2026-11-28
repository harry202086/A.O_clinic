package com.aoclinic.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.*
import com.aoclinic.system.CommunicationManager
import com.aoclinic.ui.theme.*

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
            conditions = summary.conditions,
            medications = summary.medications,
            allergies = summary.allergies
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

    val alertCount = evalResults.size + activeRisksFromDb.size
    val primaryAlertText = evalResults.firstOrNull()?.first?.riskName
        ?: activeRisksFromDb.firstOrNull()?.riskName
        ?: "تنبيه مخاطر صحية"

    val containerGradient = Brush.horizontalGradient(
        colors = listOf(
            Color(0xFFB71C1C),
            Color(0xFFD32F2F),
            Color(0xFFC62828)
        )
    )

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerGradient)
            .border(1.5.dp, Color(0xFFFF8A80), RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        Icons.Rounded.Warning,
                        contentDescription = "Medical Risk Alert",
                        tint = Color.Yellow,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "🔴 تنبيه مخاطر صحية ($alertCount تحذير)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = primaryAlertText,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFFFCDD2),
                            fontSize = 11.sp
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Text(
                            text = if (expanded) "إخفاء التفاصيل" else "عرض النصائح 🚨",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = Color.White
                    )
                }
            }

            // Expanded Advice & Action Matrix
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.3f))

                    evalResults.forEach { (rule, eval) ->
                        RiskAdviceItem(rule = rule, eval = eval)
                    }

                    activeRisksFromDb.forEach { risk ->
                        CustomRiskAdviceItem(risk = risk)
                    }

                    // Action Row: Medical Clearance Request via WhatsApp
                    if (patientPhone.isNotBlank()) {
                        Button(
                            onClick = {
                                val msg = """
                                    🩺 *طلب تقرير استشارة طبية (Medical Clearance Request)*
                                    
                                    إلى الطبيب المعالج للمريض: *$patientName*
                                    تحية طيبة وبعد،
                                    نحيطكم علماً بأن المريض يستعد لتلقي علاج لأسنان بالعيادة.
                                    نرجو التكرم بإفادتنا بموقفه الطبي بخصوص (أدوية السيولة / السكر / الضغط) وإمكانية إجراء خلع/جراحة أسنان بأمان.
                                    
                                    مع خالص الشكر والتقدير،
                                    *عيادة AO Clinic للأسنان* 🦷
                                """.trimIndent()
                                commManager.sendCustomMessage(patientPhone, msg)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, tint = Color(0xFFB71C1C), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "إرسال طلب تقرير استشارة باطنة/قلب للمريض عبر الواتساب 📲",
                                color = Color(0xFFB71C1C),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RiskAdviceItem(rule: RiskRule, eval: RuleEvaluationResult) {
    val adviceText = when (rule.ruleId) {
        "RULE_BLEEDING_ANTICOAGULANT" -> "🩸 مريض سيولة: استخدم بنج Scandonest (Mepivacaine 3% بدون أدرينالين)، تجنب الأسبيرين والكتافلام بعد الخلع، وافحص INR قبل الجراحة."
        "RULE_PENICILLIN_ALLERGY" -> "⚠️ حساسية بنسلين: ممنوع الأوجمنتين والهيبايوتك! البديل الآمن: Dalacin C (Clindamycin) أو Spiramycine."
        "RULE_UNCONTROLLED_DIABETES" -> "🩺 مريض سكر: خطورة بطء التئام الجروح، يوصى بوقاية بمضاد حيوي واستخدام بنج Scandonest."
        "RULE_HYPERTENSION_CARDIAC" -> "🫀 مريض ضغط/قلب: تجنب التخدير بالأدرينالين العالي (Epinephrine 1:100k)، استخدم Scandonest بدون أدرينالين."
        "RULE_PREGNANCY_SAFETY" -> "🤰 مريضة حامل: أدوية آمنة فقط (Category B - Paracetamol / Amoxicillin)، تجنب الكتافلام والأشعة في الثلث الأول."
        "RULE_HEPATITIS_LIVER" -> "🧪 مريض كبد/فيروس C: ضبط جرعات الباراسيتامول والتخدير المحلي."
        else -> rule.riskName
    }

    Surface(
        color = Color.Black.copy(alpha = 0.25f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Yellow, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = adviceText,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 15.sp
            )
        }
    }
}

@Composable
private fun CustomRiskAdviceItem(risk: com.aoclinic.data.db.PatientRiskEntity) {
    Surface(
        color = Color.Black.copy(alpha = 0.25f),
        shape = RoundedCornerShape(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = Color.Yellow, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "⚠️ ${risk.riskName}: ${risk.notes.ifBlank { "انتبه أثناء التخدير والإجراءات الطبية." }}",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 15.sp
            )
        }
    }
}
