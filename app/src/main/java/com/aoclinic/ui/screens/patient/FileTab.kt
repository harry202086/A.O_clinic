package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.model.v2.PatientGender
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileTab(
    patient: PatientEntity,
    familyMembers: List<PatientEntity>,
    allClinicPatients: List<PatientEntity>,
    onEditPatient: (String) -> Unit,
    onOpenPatient: (String) -> Unit,
    onLinkPatient: (String, String) -> Unit,
    onUnlinkPatient: (String) -> Unit,
    onAddNewFamilyMember: (String, String) -> Unit,
    onOpenMedicalHistory: ((String) -> Unit)? = null
) {
    val strings = LocalStrings.current
    val L = strings.patientGroup
    val generalL = strings.general
    val colors = LocalAppColors.current

    var showAddFamilySheet by remember { mutableStateOf(false) }
    var addFamilyMode by remember { mutableStateOf<String?>(null) }
    var selectedExistingPatient by remember { mutableStateOf<PatientEntity?>(null) }
    var selectedRelation by remember { mutableStateOf("Brother") }
    var searchExistingQuery by remember { mutableStateOf("") }
    var patientToUnlink by remember { mutableStateOf<PatientEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Patient Data Card
        AoCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = L.patient_data,
                        style = AoSectionStyle,
                        fontWeight = FontWeight.Bold,
                        color = colors.text
                    )
                    AoButton(
                        text = generalL.edit,
                        onClick = { onEditPatient(patient.id) },
                        style = AoButtonStyle.Secondary,
                        modifier = Modifier.height(36.dp)
                    )
                }

                HorizontalDivider(color = colors.outline)

                DetailRow(label = L.full_name, value = patient.name)
                DetailRow(label = L.age, value = "${patient.age}y")
                genderDisplayLabel(patient.gender, strings)?.let { DetailRow(label = L.gender, value = it) }
                DetailRow(label = L.phone, value = patient.phone)
                if (!patient.phone2.isNullOrBlank()) {
                    DetailRow(label = "Second Phone", value = "${patient.phone2} (${patient.phoneOwner})")
                }
                if (patient.address.isNotBlank()) {
                    DetailRow(label = L.address, value = patient.address)
                }
                if (!patient.notes.isNullOrBlank()) {
                    DetailRow(label = "Notes", value = patient.notes!!)
                }
            }
        }

        // 2. Family Card
        AoCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = L.family,
                    style = AoSectionStyle,
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                )

                if (familyMembers.isEmpty()) {
                    Text(
                        text = "No family members linked yet",
                        style = AoCaptionStyle,
                        color = colors.textMuted
                    )
                } else {
                    familyMembers.forEach { relative ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenPatient(relative.id) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                PatientAvatar(
                                    gender = if (relative.gender.equals("FEMALE", true)) PatientGender.FEMALE else PatientGender.MALE,
                                    ageYears = relative.age,
                                    size = 40.dp
                                )
                                Column {
                                    Text(
                                        text = relative.name,
                                        style = AoBodyStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.text
                                    )
                                    Text(
                                        text = relative.familyRole ?: L.family_member,
                                        style = AoCaptionStyle,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            IconButton(onClick = { patientToUnlink = relative }) {
                                Icon(Icons.Rounded.LinkOff, null, tint = colors.danger, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                AoButton(
                    text = "+ ${L.add_family_member}",
                    onClick = { showAddFamilySheet = true },
                    style = AoButtonStyle.Secondary,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 3. Medical history row (active) + 3 disabled rows marked "Coming soon"
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenMedicalHistory?.invoke(patient.id) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.MedicalServices, contentDescription = null, tint = colors.primary, modifier = Modifier.size(20.dp))
                        Text(text = L.medical_history_row, style = AoBodyStyle, fontWeight = FontWeight.Bold, color = colors.text)
                    }
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                }
            }
            ComingSoonRow(icon = Icons.Rounded.Healing, title = L.dental_history_row)
            ComingSoonRow(icon = Icons.Rounded.Image, title = L.imaging_row)
            ComingSoonRow(icon = Icons.Rounded.Description, title = L.documents_row)
        }
    }

    // Add Family Bottom Sheet
    if (showAddFamilySheet) {
        ModalBottomSheet(onDismissRequest = { showAddFamilySheet = false; addFamilyMode = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(text = L.add_family_member, style = AoSectionStyle, fontWeight = FontWeight.Bold, color = colors.text)

                if (addFamilyMode == null) {
                    AoButton(
                        text = L.from_existing_patients,
                        onClick = { addFamilyMode = "existing" },
                        style = AoButtonStyle.Primary,
                        modifier = Modifier.fillMaxWidth()
                    )
                    AoButton(
                        text = L.new_patient_sheet,
                        onClick = {
                            showAddFamilySheet = false
                            onAddNewFamilyMember(patient.phone, patient.address)
                        },
                        style = AoButtonStyle.Secondary,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (addFamilyMode == "existing") {
                    AoTextField(
                        value = searchExistingQuery,
                        onValueChange = { searchExistingQuery = it },
                        label = "Search patient...",
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textMuted) }
                    )
                    val filtered = allClinicPatients.filter { it.id != patient.id && (it.name.contains(searchExistingQuery, true) || it.phone.contains(searchExistingQuery)) }
                    Box(modifier = Modifier.height(180.dp)) {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filtered, key = { it.id }) { p ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedExistingPatient = p }
                                        .background(if (selectedExistingPatient?.id == p.id) colors.surfaceAlt else Color.Transparent, AoTheme.shapes.card)
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(p.name, style = AoBodyStyle, color = colors.text)
                                    Text(p.phone, style = AoCaptionStyle, color = colors.textMuted)
                                }
                            }
                        }
                    }

                    if (selectedExistingPatient != null) {
                        Text(text = L.select_relation, style = AoLabelStyle, color = colors.textMuted)
                        val relations = listOf("Father", "Mother", "Brother", "Sister", "Husband", "Wife", "Son", "Daughter", "Uncle", "Aunt", "Grandfather", "Grandmother", "Other")
                        Box(modifier = Modifier.height(140.dp)) {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(relations) { rel ->
                                    TextButton(onClick = { selectedRelation = rel }) {
                                        Text(rel, color = if (selectedRelation == rel) colors.primary else colors.text)
                                    }
                                }
                            }
                        }

                        AoButton(
                            text = generalL.confirm,
                            onClick = {
                                val target = selectedExistingPatient
                                if (target != null) {
                                    onLinkPatient(target.id, selectedRelation)
                                    showAddFamilySheet = false
                                    addFamilyMode = null
                                    selectedExistingPatient = null
                                }
                            },
                            style = AoButtonStyle.Primary,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }

    // Unlink confirmation dialog
    patientToUnlink?.let { target ->
        AlertDialog(
            onDismissRequest = { patientToUnlink = null },
            containerColor = LocalAppColors.current.surface,
            title = { Text(L.unlink) },
            text = { Text(L.unlink_confirm) },
            confirmButton = {
                TextButton(onClick = {
                    onUnlinkPatient(target.id)
                    patientToUnlink = null
                }) {
                    Text(generalL.confirm, color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { patientToUnlink = null }) {
                    Text(generalL.cancel)
                }
            }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = AoCaptionStyle, color = colors.textMuted)
        Text(text = value, style = AoCaptionStyle, fontWeight = FontWeight.SemiBold, color = colors.text)
    }
}

@Composable
private fun ComingSoonRow(icon: ImageVector, title: String) {
    val colors = LocalAppColors.current
    AoCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, tint = colors.textMuted.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.width(12.dp))
                Text(text = title, style = AoBodyStyle, color = colors.textMuted.copy(alpha = 0.5f))
            }
            AoPill(text = LocalStrings.current.patientGroup.coming_soon, tone = AoPillTone.Neutral)
        }
    }
}
