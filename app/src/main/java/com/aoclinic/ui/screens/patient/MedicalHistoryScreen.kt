package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.PatientAllergyEntity
import com.aoclinic.data.db.PatientConditionEntity
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.PatientMedicationEntity
import com.aoclinic.domain.MedicalHistoryCatalog
import com.aoclinic.domain.MedicalHistoryItem
import com.aoclinic.domain.MedicalHistorySection
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicalHistoryScreen(
    patientId: String,
    vm: MedicalHistoryVm = hiltViewModel(),
    onBack: () -> Unit
) {
    val uiState by vm.uiState.collectAsState()
    val strings = LocalStrings.current
    val isArabic = (strings == ArabicStrings) || (strings.save == "حفظ")
    val medHistL = strings.medicalHistoryGroup

    val snackbarHostState = remember { SnackbarHostState() }

    var showAddAllergyDialog by remember { mutableStateOf(false) }
    var showAddConditionDialog by remember { mutableStateOf(false) }
    var showAddMedicationDialog by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.error) {
        uiState.error?.let { err ->
            snackbarHostState.showSnackbar(err.message)
            vm.dismissError()
        }
    }

    GlassBackground {
        if (uiState.isLoading && uiState.patient == null) {
            LoadingScreen()
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = LocalAppColors.current.background,
                topBar = {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = LocalAppColors.current.surface,
                        tonalElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = strings.back,
                                    tint = LocalAppColors.current.text
                                )
                            }
                            Column {
                                Text(
                                    text = medHistL.title,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.text
                                )
                                uiState.patient?.let { p ->
                                    Text(
                                        text = p.name,
                                        fontSize = 12.sp,
                                        color = LocalAppColors.current.textMuted
                                    )
                                }
                            }
                        }
                    }
                }
            ) { padding ->
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(bottom = 32.dp)
                ) {
                    // 1. ALLERGIES SECTION
                    item {
                        MedicalHistorySectionCard(
                            title = medHistL.allergies_section,
                            section = MedicalHistorySection.ALLERGY,
                            catalogItems = MedicalHistoryCatalog.itemsForSection(MedicalHistorySection.ALLERGY),
                            allergies = uiState.allergies,
                            conditions = emptyList(),
                            medications = emptyList(),
                            canEdit = uiState.canEdit,
                            isArabic = isArabic,
                            addedPillText = medHistL.added_pill,
                            addOtherText = medHistL.add_other,
                            onToggleAllergy = { item, enable, existing -> vm.toggleAllergy(item, enable, existing) },
                            onToggleCondition = { _, _, _ -> },
                            onToggleMedication = { _, _, _ -> },
                            onAddOther = { showAddAllergyDialog = true }
                        )
                    }

                    // 2. CHRONIC CONDITIONS SECTION
                    item {
                        MedicalHistorySectionCard(
                            title = medHistL.conditions_section,
                            section = MedicalHistorySection.CONDITION,
                            catalogItems = MedicalHistoryCatalog.itemsForSection(MedicalHistorySection.CONDITION),
                            allergies = emptyList(),
                            conditions = uiState.conditions,
                            medications = emptyList(),
                            canEdit = uiState.canEdit,
                            isArabic = isArabic,
                            addedPillText = medHistL.added_pill,
                            addOtherText = medHistL.add_other,
                            onToggleAllergy = { _, _, _ -> },
                            onToggleCondition = { item, enable, existing -> vm.toggleCondition(item, enable, existing) },
                            onToggleMedication = { _, _, _ -> },
                            onAddOther = { showAddConditionDialog = true }
                        )
                    }

                    // 3. MEDICATIONS SECTION
                    item {
                        MedicalHistorySectionCard(
                            title = medHistL.medications_section,
                            section = MedicalHistorySection.MEDICATION,
                            catalogItems = MedicalHistoryCatalog.itemsForSection(MedicalHistorySection.MEDICATION),
                            allergies = emptyList(),
                            conditions = emptyList(),
                            medications = uiState.medications,
                            canEdit = uiState.canEdit,
                            isArabic = isArabic,
                            addedPillText = medHistL.added_pill,
                            addOtherText = medHistL.add_other,
                            onToggleAllergy = { _, _, _ -> },
                            onToggleCondition = { _, _, _ -> },
                            onToggleMedication = { item, enable, existing -> vm.toggleMedication(item, enable, existing) },
                            onAddOther = { showAddMedicationDialog = true }
                        )
                    }

                    // 4. FROM THE OLD RECORD (READ-ONLY)
                    uiState.patient?.let { patient ->
                        if (hasOldRecordData(patient)) {
                            item {
                                OldRecordCard(
                                    patient = patient,
                                    title = medHistL.old_record_title,
                                    strings = strings
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Dialogs
    if (showAddAllergyDialog) {
        AddAllergyDialog(
            onDismiss = { showAddAllergyDialog = false },
            onConfirm = { allergen, type, severity, reaction ->
                vm.addAllergy(allergen, type, severity, reaction)
                showAddAllergyDialog = false
            }
        )
    }

    if (showAddConditionDialog) {
        AddConditionDialog(
            onDismiss = { showAddConditionDialog = false },
            onConfirm = { name, severity, notes ->
                vm.addCondition(name, severity, notes)
                showAddConditionDialog = false
            }
        )
    }

    if (showAddMedicationDialog) {
        AddMedicationDialog(
            onDismiss = { showAddMedicationDialog = false },
            onConfirm = { name, dose, frequency, indication ->
                vm.addMedication(name, dose, frequency, indication)
                showAddMedicationDialog = false
            }
        )
    }
}

@Composable
private fun MedicalHistorySectionCard(
    title: String,
    section: MedicalHistorySection,
    catalogItems: List<MedicalHistoryItem>,
    allergies: List<PatientAllergyEntity>,
    conditions: List<PatientConditionEntity>,
    medications: List<PatientMedicationEntity>,
    canEdit: Boolean,
    isArabic: Boolean,
    addedPillText: String,
    addOtherText: String,
    onToggleAllergy: (MedicalHistoryItem, Boolean, PatientAllergyEntity?) -> Unit,
    onToggleCondition: (MedicalHistoryItem, Boolean, PatientConditionEntity?) -> Unit,
    onToggleMedication: (MedicalHistoryItem, Boolean, PatientMedicationEntity?) -> Unit,
    onAddOther: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surface,
        border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.primary
            )

            HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))

            // Catalog Items
            catalogItems.forEach { item ->
                when (section) {
                    MedicalHistorySection.ALLERGY -> {
                        val existing = allergies.firstOrNull {
                            it.allergen.equals(item.key, true) ||
                            it.allergen.equals(item.labelEn, true) ||
                            it.allergen.equals(item.labelAr, true)
                        }
                        val isChecked = existing != null && existing.lifecycleState == "ACTIVE"
                        val details = existing?.takeIf { isChecked }?.let {
                            listOfNotNull(it.severity.takeIf { s -> s != "UNKNOWN" }, it.reactionDescription.takeIf { r -> r.isNotBlank() }).joinToString(" · ")
                        }

                        CatalogRow(
                            label = if (isArabic) item.labelAr else item.labelEn,
                            isChecked = isChecked,
                            details = details,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleAllergy(item, enable, existing) }
                        )
                    }

                    MedicalHistorySection.CONDITION -> {
                        val existing = conditions.firstOrNull {
                            it.conditionName.equals(item.key, true) ||
                            it.conditionName.equals(item.labelEn, true) ||
                            it.conditionName.equals(item.labelAr, true) ||
                            it.normalizedName.equals(item.key, true)
                        }
                        val isChecked = existing != null && existing.clinicalStatus == "ACTIVE"
                        val details = existing?.takeIf { isChecked }?.let {
                            val onsetStr = if (it.onsetDate > 0L) "since ${SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(it.onsetDate))}" else null
                            listOfNotNull(onsetStr, it.notes.takeIf { n -> n.isNotBlank() }).joinToString(" · ")
                        }

                        CatalogRow(
                            label = if (isArabic) item.labelAr else item.labelEn,
                            isChecked = isChecked,
                            details = details,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleCondition(item, enable, existing) }
                        )
                    }

                    MedicalHistorySection.MEDICATION -> {
                        val existing = medications.firstOrNull {
                            it.medicationName.equals(item.key, true) ||
                            it.medicationName.equals(item.labelEn, true) ||
                            it.medicationName.equals(item.labelAr, true)
                        }
                        val isChecked = existing != null && existing.status == "ACTIVE"
                        val details = existing?.takeIf { isChecked }?.let {
                            val doseStr = listOfNotNull(it.dose.takeIf { d -> d.isNotBlank() }, it.unit.takeIf { u -> u.isNotBlank() }).joinToString(" ")
                            listOfNotNull(doseStr.takeIf { d -> d.isNotBlank() }, it.frequency.takeIf { f -> f.isNotBlank() }).joinToString(" · ")
                        }

                        CatalogRow(
                            label = if (isArabic) item.labelAr else item.labelEn,
                            isChecked = isChecked,
                            details = details,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleMedication(item, enable, existing) }
                        )
                    }
                }
            }

            // Custom Recorded Items (Not in Catalog)
            when (section) {
                MedicalHistorySection.ALLERGY -> {
                    val catalogKeys = catalogItems.flatMap { listOf(it.key.lowercase(), it.labelEn.lowercase(), it.labelAr.lowercase()) }.toSet()
                    val customAllergies = allergies.filter { it.lifecycleState == "ACTIVE" && it.allergen.lowercase() !in catalogKeys }
                    customAllergies.forEach { alg ->
                        val details = listOfNotNull(alg.severity.takeIf { s -> s != "UNKNOWN" }, alg.reactionDescription.takeIf { r -> r.isNotBlank() }).joinToString(" · ")
                        CustomRow(
                            label = alg.allergen,
                            addedPillText = addedPillText,
                            details = details,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleAllergy(MedicalHistoryItem(alg.allergen, alg.allergen, alg.allergen, MedicalHistorySection.ALLERGY), enable, alg) }
                        )
                    }
                }

                MedicalHistorySection.CONDITION -> {
                    val catalogKeys = catalogItems.flatMap { listOf(it.key.lowercase(), it.labelEn.lowercase(), it.labelAr.lowercase()) }.toSet()
                    val customConditions = conditions.filter { it.clinicalStatus == "ACTIVE" && it.conditionName.lowercase() !in catalogKeys && it.normalizedName.lowercase() !in catalogKeys }
                    customConditions.forEach { cond ->
                        val onsetStr = if (cond.onsetDate > 0L) "since ${SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(Date(cond.onsetDate))}" else null
                        val details = listOfNotNull(onsetStr, cond.notes.takeIf { n -> n.isNotBlank() }).joinToString(" · ")
                        CustomRow(
                            label = cond.conditionName,
                            addedPillText = addedPillText,
                            details = details,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleCondition(MedicalHistoryItem(cond.conditionName, cond.conditionName, cond.conditionName, MedicalHistorySection.CONDITION), enable, cond) }
                        )
                    }
                }

                MedicalHistorySection.MEDICATION -> {
                    val catalogKeys = catalogItems.flatMap { listOf(it.key.lowercase(), it.labelEn.lowercase(), it.labelAr.lowercase()) }.toSet()
                    val customMedications = medications.filter { it.status == "ACTIVE" && it.medicationName.lowercase() !in catalogKeys }
                    customMedications.forEach { med ->
                        val doseStr = listOfNotNull(med.dose.takeIf { d -> d.isNotBlank() }, med.unit.takeIf { u -> u.isNotBlank() }).joinToString(" ")
                        val details = listOfNotNull(doseStr.takeIf { d -> d.isNotBlank() }, med.frequency.takeIf { f -> f.isNotBlank() }).joinToString(" · ")
                        CustomRow(
                            label = med.medicationName,
                            addedPillText = addedPillText,
                            details = details,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleMedication(MedicalHistoryItem(med.medicationName, med.medicationName, med.medicationName, MedicalHistorySection.MEDICATION), enable, med) }
                        )
                    }
                }
            }

            // Dashed "+ Other" Row
            if (canEdit) {
                Surface(
                    onClick = onAddOther,
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, LocalAppColors.current.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = LocalAppColors.current.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = addOtherText,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LocalAppColors.current.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CatalogRow(
    label: String,
    isChecked: Boolean,
    details: String?,
    canEdit: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = LocalAppColors.current.text
            )
            if (isChecked && !details.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = details,
                    fontSize = 11.sp,
                    color = LocalAppColors.current.textMuted
                )
            }
        }

        Switch(
            checked = isChecked,
            onCheckedChange = onCheckedChange,
            enabled = canEdit,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalAppColors.current.surface,
                checkedTrackColor = LocalAppColors.current.primary,
                uncheckedThumbColor = LocalAppColors.current.surface,
                uncheckedTrackColor = LocalAppColors.current.outline
            )
        )
    }
}

@Composable
private fun CustomRow(
    label: String,
    addedPillText: String,
    details: String?,
    canEdit: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = label,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = LocalAppColors.current.text
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = LocalAppColors.current.primary.copy(alpha = 0.12f),
                    border = BorderStroke(0.5.dp, LocalAppColors.current.primary.copy(alpha = 0.3f))
                ) {
                    Text(
                        text = addedPillText,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.primary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (!details.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = details,
                    fontSize = 11.sp,
                    color = LocalAppColors.current.textMuted
                )
            }
        }

        Switch(
            checked = true,
            onCheckedChange = onCheckedChange,
            enabled = canEdit,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LocalAppColors.current.surface,
                checkedTrackColor = LocalAppColors.current.primary
            )
        )
    }
}

private fun hasOldRecordData(patient: PatientEntity): Boolean {
    return patient.medicalHistory.isNotBlank() ||
            patient.chronicMeds.isNotBlank() ||
            patient.surgicalHistory.isNotBlank() ||
            patient.forbiddenDrugs.isNotBlank() ||
            patient.otherChronicConditions.isNotBlank() ||
            patient.hasHeartDisease ||
            patient.hasDiabetes ||
            patient.hasAllergy ||
            patient.isOnBloodThinners ||
            patient.hasHepatitis ||
            patient.hasPregnancy
}

@Composable
private fun OldRecordCard(
    patient: PatientEntity,
    title: String,
    strings: AppStrings
) {
    val isArabic = (strings == ArabicStrings) || (strings.save == "حفظ")
    val medHistL = strings.medicalHistoryGroup
    val patientL = strings.patientGroup

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = LocalAppColors.current.surface,
        border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.textMuted
            )

            HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))

            if (patient.medicalHistory.isNotBlank()) {
                OldRecordRow(label = patientL.medical_history, value = patient.medicalHistory)
            }
            if (patient.chronicMeds.isNotBlank()) {
                OldRecordRow(label = patientL.current_meds, value = patient.chronicMeds)
            }
            if (patient.surgicalHistory.isNotBlank()) {
                OldRecordRow(label = if (isArabic) "سجل العمليات" else "Surgical History", value = patient.surgicalHistory)
            }
            if (patient.forbiddenDrugs.isNotBlank()) {
                OldRecordRow(label = patientL.forbidden_drugs, value = patient.forbiddenDrugs)
            }
            if (patient.otherChronicConditions.isNotBlank()) {
                OldRecordRow(label = if (isArabic) "حالات أخرى" else "Other Conditions", value = patient.otherChronicConditions)
            }

            val yesText = if (isArabic) "نعم" else "Yes"
            if (patient.hasHeartDisease) OldRecordRow(label = medHistL.heart_disease, value = yesText)
            if (patient.hasDiabetes) OldRecordRow(label = medHistL.diabetes, value = yesText)
            if (patient.hasAllergy) OldRecordRow(label = medHistL.allergies, value = yesText)
            if (patient.isOnBloodThinners) OldRecordRow(label = medHistL.bleeding_disorders, value = yesText)
            if (patient.hasHepatitis) OldRecordRow(label = medHistL.hepatitis, value = yesText)
            if (patient.hasPregnancy) OldRecordRow(label = medHistL.pregnancy, value = yesText)
        }
    }
}

@Composable
private fun OldRecordRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = LocalAppColors.current.textMuted
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = LocalAppColors.current.text
        )
    }
}
