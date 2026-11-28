package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aoclinic.ui.components.AnnotationCanvas
import com.aoclinic.ui.theme.*

enum class ConsentType(val titleAr: String) {
    SURGICAL_EXTRACTION("إقرار خلع جراحي أسنان"),
    ENDODONTIC("إقرار علاج وحشو عصب"),
    ORTHODONTIC("إقرار علاج تقويم أسنان"),
    PROSTHODONTIC("إقرار تركيبات وتجميل أسنان")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DigitalConsentDialog(
    patientName: String,
    onConfirmSave: (consentType: ConsentType, signatureJson: String, notes: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedType by remember { mutableStateOf(ConsentType.SURGICAL_EXTRACTION) }
    var signatureJson by remember { mutableStateOf("") }
    var canvasKey by remember { mutableIntStateOf(0) }
    var additionalNotes by remember { mutableStateOf("") }

    val consentText = when (selectedType) {
        ConsentType.SURGICAL_EXTRACTION -> """
            أقر أنا المريض/المريضة: ($patientName)
            بأنني قد وافقت بكامل إرادتي على إجراء عملية خلع جراحي للسن/الضرس المحدد، وقد قام الطبيب المعالج بشرح كافة خطوات العلاج، ونوع التخدير المحلي المستخدم، والمضاعفات المحتملة (مثل النزيف، التورم المؤقت، أو الألم).
            كما أتعهد باتباع كافة التعليمات الطبية لما بعد الخلع الجراحي.
        """.trimIndent()
        ConsentType.ENDODONTIC -> """
            أقر أنا المريض/المريضة: ($patientName)
            بأنني قد أحيطت علماً بخطة علاج وحشو العصب للضرس المحدد، وتفاصيل تنظيف القنوات وحشوها، واحتمالية الحاجة لتغليف السن بالطربوش/التاج لحمايته من الكسر لاحقاً.
            وأوافق على بدء خطوات العلاج الموصوفة.
        """.trimIndent()
        ConsentType.ORTHODONTIC -> """
            أقر أنا المريض/المريضة: ($patientName)
            بأنني أوافق على البدء في خطة تقويم الأسنان، والتنقل بين الأسلاك والفصوص التقويمية، والالتزام بزيارات الضبط الشهرية وتنظيف الأسنان الدوري لتجنب التسوس وتضخم اللثة.
        """.trimIndent()
        ConsentType.PROSTHODONTIC -> """
            أقر أنا المريض/المريضة: ($patientName)
            بأنني قد وافقت على خطة التركيبات الثابتة/المتحركة، واختيار درجة لون ونوع التركيبة (زيركون / إيماكس / بورسيلين)، والموافقة على شكل وتجربة الشمع/المعدن قبل التثبيت النهائي.
        """.trimIndent()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Layer1,
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.90f)
                .padding(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Dialog Title Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "✍️ الإقرار الطبي الإلكتروني (Consent Form)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "إغلاق", tint = TextSecondary)
                    }
                }

                // Consent Type Filter Chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConsentType.entries.forEach { type ->
                        val isSelected = selectedType == type
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedType = type },
                            label = { Text(type.titleAr, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = CyanDim,
                                selectedLabelColor = Cyan
                            )
                        )
                    }
                }

                // Legal/Medical Consent Text Box
                Card(
                    colors = CardDefaults.cardColors(containerColor = Layer2),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "نص الإقرار الطبي الرسمى:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = Cyan
                        )
                        Text(
                            text = consentText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            lineHeight = 20.sp
                        )
                    }
                }

                // Interactive Touch Signature Canvas
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "توقيع المريض باليد / القلم الذكي على الشاشة:",
                            style = MaterialTheme.typography.labelMedium,
                            color = Gold,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                signatureJson = ""
                                canvasKey++
                            },
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(14.dp), tint = TextSecondary)
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("مسح التوقيع", fontSize = 10.sp, color = TextSecondary)
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White)
                            .border(1.5.dp, if (signatureJson.isNotBlank()) Cyan else Layer3, RoundedCornerShape(8.dp))
                    ) {
                        key(canvasKey) {
                            AnnotationCanvas(
                                strokeColor = Color.Black,
                                strokeWidth = 6f,
                                onPathsChanged = { json -> signatureJson = json },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        if (signatureJson.isBlank()) {
                            Text(
                                text = "وقع هنا بإصبعك ✍️",
                                color = Color.LightGray,
                                fontSize = 12.sp,
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("إلغاء", color = TextSecondary)
                    }

                    Button(
                        onClick = {
                            onConfirmSave(selectedType, signatureJson, additionalNotes)
                        },
                        enabled = signatureJson.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("حفظ الإقرار", fontWeight = FontWeight.Bold, color = Color.Black)
                    }
                }
            }
        }
    }
}
