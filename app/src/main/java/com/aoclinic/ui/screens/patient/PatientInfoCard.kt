package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*

@Composable
fun PatientInfoCard(
    patient: PatientEntity,
    family: List<PatientEntity>,
    role: UserRole,
    onOpenPatient: (String) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onGeneratePdf: () -> Unit,
    onTransfer: () -> Unit,
    canEdit: Boolean,
    onWhatsApp: (String, String) -> Unit = { _, _ -> }
) {
    val L = LocalStrings.current
    AOClinicCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = PrimaryBlue.copy(alpha = 0.1f),
                    modifier = Modifier.size(60.dp),
                    border = BorderStroke(1.dp, PrimaryBlue.copy(0.2f))
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AOClinicText(
                            patient.name.take(1).uppercase(),
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    AOClinicText(patient.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                    AOClinicText("${patient.age} years • ${patient.gender}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(0.6f))
                    if (patient.phone.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            IconButton(
                                onClick = { onWhatsApp(patient.phone, patient.name) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Chat, null, modifier = Modifier.size(14.dp), tint = Color(0xFF25D366))
                            }
                            Spacer(Modifier.width(6.dp))
                            AOClinicText(patient.phone, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
                        }
                    }
                }
            }

            if (patient.medicalHistory.isNotBlank() || patient.otherChronicConditions.isNotBlank() || patient.hasDiabetes || patient.hasHeartDisease) {
                Spacer(Modifier.height(12.dp))
                Surface(
                    color = Gold.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, Gold.copy(0.2f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Legacy Medical History / Notes", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Gold)
                        if (patient.medicalHistory.isNotBlank()) {
                            Text(patient.medicalHistory, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                        }
                        val flags = mutableListOf<String>()
                        if (patient.hasDiabetes) flags.add("Diabetes")
                        if (patient.hasHeartDisease) flags.add("Heart Disease")
                        if (patient.otherChronicConditions.isNotBlank()) flags.add(patient.otherChronicConditions)
                        if (flags.isNotEmpty()) {
                            Text("Chronic Flags: ${flags.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = TextSecondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            if (family.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                AOClinicText(L.family_members, style = MaterialTheme.typography.labelSmall, color = PrimaryBlue.copy(alpha = 0.7f))
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(family) { member ->
                        AssistChip(
                            onClick = { onOpenPatient(member.id) },
                            label = { Text(member.name, color = Color.White, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = { Icon(Icons.Rounded.Person, null, Modifier.size(12.dp), tint = Color.White.copy(alpha = 0.6f)) },
                            colors = AssistChipDefaults.assistChipColors(containerColor = Color.White.copy(alpha = 0.05f)),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }
            }

            if (canEdit) {
                Spacer(Modifier.height(20.dp))
                HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PatientInfoAction(Icons.Rounded.PictureAsPdf, L.files, Color(0xFF6366F1), onGeneratePdf)
                    PatientInfoAction(Icons.Rounded.Share, L.transfer_case, AccentPurple, onTransfer)
                    if (canEdit && role != UserRole.ASSISTANT) {
                        PatientInfoAction(Icons.Rounded.Edit, L.edit, SuccessEmerald, onEdit)
                        PatientInfoAction(Icons.Rounded.Delete, L.delete, ErrorRose, onDelete)
                    }
                }
            }
        }
    }
}

@Composable
fun PatientInfoAction(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 12.dp)
    ) {
        Icon(icon, null, tint = color.copy(alpha = 0.9f), modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(0.5f), fontSize = 10.sp)
    }
}
