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
import com.aoclinic.domain.*
import com.aoclinic.domain.model.v2.PatientGender
import com.aoclinic.domain.model.v2.genderFromStored
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MedicalHistoryScreen(
    patientId: String,
    vm: MedicalHistoryVm = hiltViewModel(),
    onBack: () -> Unit
) {
    val uiState by vm.uiState.collectAsState()
    val longitudinalSummary by vm.longitudinalSummary.collectAsState()
    val strings = LocalStrings.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)
    val medHistL = strings.medicalHistoryGroup

    val snackbarHostState = remember { SnackbarHostState() }

    var showAddOtherSection by remember { mutableStateOf<MedicalHistorySection?>(null) }
    var showAddRiskDialog by remember { mutableStateOf(false) }
    var showAddSurgeryDialog by remember { mutableStateOf(false) }
    var editingAllergy by remember { mutableStateOf<PatientAllergyEntity?>(null) }
    var editingCondition by remember { mutableStateOf<PatientConditionEntity?>(null) }
    var editingMedication by remember { mutableStateOf<PatientMedicationEntity?>(null) }
    var editingPregnancy by remember { mutableStateOf<PatientConditionEntity?>(null) }
    val isAllergySubmitting by vm.isAllergySubmitting.collectAsState()
    val isConditionSubmitting by vm.isConditionSubmitting.collectAsState()
    val isMedicationSubmitting by vm.isMedicationSubmitting.collectAsState()
    val isRiskSubmitting by vm.isRiskSubmitting.collectAsState()
    val isSurgicalSubmitting by vm.isSurgicalSubmitting.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(uiState.error) {
        uiState.error?.let { err ->
            snackbarHostState.showSnackbar(err.message)
            vm.dismissError()
        }
    }

    GlassBackground {
        if (uiState.isLoading) {
            LoadingScreen()
        } else if (uiState.patient == null) {
            Scaffold(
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
                            Text(
                                text = medHistL.title,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.text
                            )
                        }
                    }
                }
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    ErrorState(
                        message = medHistL.patient_not_found,
                        onRetry = onBack
                    )
                }
            }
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
                    // -1.5 SMART MEDICAL RISK ALERT BANNER
                    item {
                        SmartRiskBannerBar(
                            summary = longitudinalSummary,
                            patientName = uiState.patient?.name ?: "",
                            patientPhone = uiState.patient?.phone ?: ""
                        )
                    }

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
                            showAllFormat = medHistL.show_all,
                            showLessText = medHistL.show_less,
                            onToggleAllergy = { item, enable, existing ->
                                if (enable) {
                                    editingAllergy = existing ?: PatientAllergyEntity(
                                        id = "",
                                        allergen = if (isArabic) item.labelAr else item.labelEn,
                                        allergyType = (item.allergyType ?: MedicalHistoryAllergyType.DRUG).name,
                                        severity = "UNKNOWN",
                                        catalogKey = item.key
                                    )
                                } else {
                                    vm.toggleAllergy(item, false, existing)
                                }
                            },
                            onToggleCondition = { _, _, _ -> },
                            onToggleMedication = { _, _, _ -> },
                            onAddOther = { showAddOtherSection = MedicalHistorySection.ALLERGY },
                            onEditAllergy = { editingAllergy = it },
                            onVerifyAllergy = { id -> vm.verifyAllergy(id) },
                            onRefuteAllergy = { id -> vm.refuteAllergy(id) }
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
                            showAllFormat = medHistL.show_all,
                            showLessText = medHistL.show_less,
                            onToggleAllergy = { _, _, _ -> },
                            onToggleCondition = { item, enable, existing ->
                                if (enable) {
                                    editingCondition = existing ?: PatientConditionEntity(
                                        id = "",
                                        conditionName = if (isArabic) item.labelAr else item.labelEn,
                                        catalogKey = item.key,
                                        severity = "UNKNOWN"
                                    )
                                } else {
                                    vm.toggleCondition(item, false, existing)
                                }
                            },
                            onToggleMedication = { _, _, _ -> },
                            onAddOther = { showAddOtherSection = MedicalHistorySection.CONDITION },
                            onEditCondition = { editingCondition = it },
                            onVerifyCondition = { id -> vm.verifyCondition(id) },
                            onRefuteCondition = { id -> vm.refuteCondition(id) },
                            onResolveCondition = { id -> vm.resolveCondition(id) }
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
                            showAllFormat = medHistL.show_all,
                            showLessText = medHistL.show_less,
                            onToggleAllergy = { _, _, _ -> },
                            onToggleCondition = { _, _, _ -> },
                            onToggleMedication = { item, enable, existing ->
                                if (enable) {
                                    editingMedication = existing ?: PatientMedicationEntity(
                                        id = "",
                                        medicationName = if (isArabic) item.labelAr else item.labelEn,
                                        catalogKey = item.key
                                    )
                                } else {
                                    vm.toggleMedication(item, false, existing)
                                }
                            },
                            onAddOther = { showAddOtherSection = MedicalHistorySection.MEDICATION },
                            onEditMedication = { editingMedication = it }
                        )
                    }

                    // 3.5 PREGNANCY CARD (Female patients only) - Exactly ONE card
                    uiState.patient?.let { patient ->
                        if (genderFromStored(patient.gender) == PatientGender.FEMALE) {
                            item {
                                val pregnancyNames = setOf("pregnancy", "pregnant", "حامل", "حبلى", "حمل")
                                val pregnancyCondition = uiState.conditions.firstOrNull { !it.isDeleted && (it.catalogKey == "pregnancy" || it.conditionName.trim().lowercase() in pregnancyNames || it.normalizedName in pregnancyNames) }
                                val isChecked = pregnancyCondition != null && pregnancyCondition.clinicalStatus == "ACTIVE"

                                val pregnancyText = pregnancyCondition
                                    ?.takeIf { isChecked && it.onsetDate > 0L && it.dateSource == "LMP" }
                                    ?.let { cond ->
                                    val now = System.currentTimeMillis()
                                    val diffMs = now - cond.onsetDate
                                    val msIn294Days = 294L * 24 * 60 * 60 * 1000L
                                    val msIn280Days = 280L * 24 * 60 * 60 * 1000L
                                    if (diffMs in 0L..msIn294Days) {
                                        val totalDays = diffMs / (24L * 60L * 60L * 1000L)
                                        val weeks = totalDays / 7
                                        val days = (totalDays % 7).toInt()
                                        val gestationalStr = if (isArabic) {
                                            val wText = when (weeks.toInt()) {
                                                0 -> ""
                                                1 -> "أسبوع واحد"
                                                2 -> "أسبوعان"
                                                in 3..10 -> "$weeks أسابيع"
                                                else -> "$weeks أسبوعاً"
                                            }
                                            val dText = when (days) {
                                                0 -> ""
                                                1 -> "يوم واحد"
                                                2 -> "يومان"
                                                in 3..10 -> "$days أيام"
                                                else -> "$days يوماً"
                                            }
                                            when {
                                                weeks > 0 && days > 0 -> "$wText و $dText"
                                                weeks > 0 -> wText
                                                days > 0 -> dText
                                                else -> "اليوم الأول"
                                            }
                                        } else {
                                            val wText = if (weeks == 0L) "" else if (weeks == 1L) "1w" else "${weeks}w"
                                            val dText = if (days == 0) "" else if (days == 1) "1d" else "${days}d"
                                            listOfNotNull(wText.takeIf { it.isNotBlank() }, dText.takeIf { it.isNotBlank() }).joinToString(" ").ifBlank { "0d" }
                                        }
                                        val eddMs = cond.onsetDate + msIn280Days
                                        val locale = if (isArabic) Locale("ar") else Locale.ENGLISH
                                        val eddStr = SimpleDateFormat("d MMMM yyyy", locale).format(Date(eddMs))
                                        val eddPrefix = medHistL.estimated_due_date_prefix
                                        "$gestationalStr · $eddPrefix$eddStr"
                                    } else null
                                }
                                val pregnancyNeedsLmp = isChecked && pregnancyText == null

                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    color = LocalAppColors.current.surface,
                                    border = BorderStroke(0.5.dp, LocalAppColors.current.outline)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isChecked && uiState.canEdit && pregnancyCondition != null) Modifier.clickable { editingPregnancy = pregnancyCondition } else Modifier)
                                            .padding(16.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = medHistL.pregnancy,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = LocalAppColors.current.primary
                                            )
                                            if (isChecked && pregnancyText != null) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = pregnancyText,
                                                    fontSize = 12.sp,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                            if (pregnancyNeedsLmp) {
                                                Spacer(Modifier.height(4.dp))
                                                Text(
                                                    text = medHistL.pregnancy_needs_lmp,
                                                    fontSize = 12.sp,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                        }

                                        Switch(
                                            checked = isChecked,
                                            onCheckedChange = { enable ->
                                                if (enable) {
                                                    editingPregnancy = pregnancyCondition ?: PatientConditionEntity(
                                                        id = "",
                                                        conditionName = if (isArabic) "حمل" else "Pregnancy",
                                                        catalogKey = "pregnancy",
                                                        clinicalStatus = "ACTIVE",
                                                        severity = "UNKNOWN"
                                                    )
                                                } else {
                                                    pregnancyCondition?.let { cond ->
                                                        scope.launch {
                                                            vm.toggleCondition(MedicalHistoryItem("pregnancy", "حمل", "Pregnancy", MedicalHistorySection.CONDITION), false, cond)
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = uiState.canEdit,
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = LocalAppColors.current.surface,
                                                checkedTrackColor = LocalAppColors.current.primary,
                                                uncheckedThumbColor = LocalAppColors.current.surface,
                                                uncheckedTrackColor = LocalAppColors.current.outline
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 4. RISKS SECTION
                    item {
                        val totalRisks = uiState.risks.filter { !it.isDeleted }
                        val activeRisks = totalRisks.filter { it.clinicalStatus == "ACTIVE" && !it.isSuppressed }
                        val hiddenRisks = totalRisks.size - activeRisks.size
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
                                    text = "${medHistL.risks_and_alerts} (${activeRisks.size})",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.primary
                                )
                                HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))
                                if (activeRisks.isEmpty()) {
                                    Text(
                                        text = medHistL.no_recorded_items,
                                        fontSize = 13.sp,
                                        color = LocalAppColors.current.textMuted
                                    )
                                } else {
                                    activeRisks.forEach { risk ->
                                        val isMachineNotes = risk.provenanceSource == "SYSTEM_DERIVED" || risk.notes.startsWith("Automatically derived")
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = risk.riskName,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = LocalAppColors.current.text
                                                )
                                                if (risk.provenanceSource != "SYSTEM_DERIVED" && risk.notes.isNotBlank() && !isMachineNotes) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = risk.notes,
                                                        fontSize = 11.sp,
                                                        color = LocalAppColors.current.textMuted
                                                    )
                                                }
                                            }
                                            val chipColor = if (risk.severity == "SEVERE") LocalAppColors.current.danger else LocalAppColors.current.warning
                                            Surface(
                                                shape = RoundedCornerShape(4.dp),
                                                color = chipColor.copy(alpha = 0.12f),
                                                border = BorderStroke(0.5.dp, chipColor.copy(alpha = 0.3f))
                                            ) {
                                                Text(
                                                    text = formatSeverity(risk.severity, medHistL),
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = chipColor,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                if (hiddenRisks > 0) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(
                                        text = String.format(Locale.getDefault(), medHistL.older_records_hidden, hiddenRisks),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LocalAppColors.current.textMuted,
                                        fontSize = 10.sp
                                    )
                                }

                                if (uiState.canEdit) {
                                    Surface(
                                        onClick = { showAddRiskDialog = true },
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
                                                text = medHistL.add_risk,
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

                    // 5. SURGICAL HISTORY SECTION
                    item {
                        val activeSurgs = uiState.surgicalHistories.filter { it.verificationStatus != "ENTERED_IN_ERROR" && it.verificationStatus != "ERROR" }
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
                                    text = "${medHistL.surgical_history} (${activeSurgs.size})",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.primary
                                )
                                HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))
                                if (activeSurgs.isEmpty()) {
                                    Text(
                                        text = medHistL.no_recorded_items,
                                        fontSize = 13.sp,
                                        color = LocalAppColors.current.textMuted
                                    )
                                } else {
                                    activeSurgs.forEach { surg ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = surg.procedureName,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = LocalAppColors.current.text
                                                )
                                                val ageDesc = when {
                                                    surg.ageAtEvent != null -> String.format(Locale.getDefault(), medHistL.surgical_age_at_event_format, surg.ageAtEvent)
                                                    surg.ageRangeStart != null && surg.ageRangeEnd != null -> String.format(Locale.getDefault(), medHistL.surgical_age_range_format, surg.ageRangeStart, surg.ageRangeEnd)
                                                    surg.eventYear != null -> String.format(Locale.getDefault(), medHistL.surgical_year_format, surg.eventYear)
                                                    else -> surg.datePrecision
                                                }?.takeIf { it.isNotBlank() }
                                                if (ageDesc != null) {
                                                    Spacer(Modifier.height(2.dp))
                                                    Text(
                                                        text = ageDesc,
                                                        fontSize = 11.sp,
                                                        color = LocalAppColors.current.textMuted
                                                    )
                                                }
                                            }
                                            if (surg.verificationStatus == "CONFIRMED") {
                                                StatusBadge(BadgeStyle.DONE, translateState(surg.verificationStatus, medHistL))
                                            } else if (surg.verificationStatus == "REFUTED") {
                                                StatusBadge(BadgeStyle.CANCELLED, translateState(surg.verificationStatus, medHistL))
                                            } else {
                                                StatusBadge(BadgeStyle.WARNING, translateState(surg.verificationStatus, medHistL))
                                            }
                                        }
                                    }
                                }

                                if (uiState.canEdit) {
                                    Surface(
                                        onClick = { showAddSurgeryDialog = true },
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
                                                text = medHistL.add_surgery,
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

                    // 6. FROM THE OLD RECORD (READ-ONLY)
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

    // Small "+ Other" Sheet
    showAddOtherSection?.let { section ->
        AddOtherItemSheet(
            section = section,
            onDismiss = { showAddOtherSection = null },
            onSave = { name ->
                scope.launch {
                    val res = when (section) {
                        MedicalHistorySection.ALLERGY -> vm.addAllergy(name, "OTHER", "UNKNOWN", "")
                        MedicalHistorySection.CONDITION -> vm.addCondition(name, "UNKNOWN", "")
                        MedicalHistorySection.MEDICATION -> vm.addMedication(name, "", "", "")
                    }
                    if (res is AppResult.Success) {
                        showAddOtherSection = null
                    }
                }
            }
        )
    }

    if (showAddRiskDialog) {
        AddRiskDialog(
            onDismiss = { if (!isRiskSubmitting) showAddRiskDialog = false },
            onConfirm = { name, severity, notes ->
                scope.launch {
                    val res = vm.addRisk(name, severity, notes)
                    if (res is AppResult.Success) {
                        showAddRiskDialog = false
                    }
                }
            }
        )
    }

    if (showAddSurgeryDialog) {
        AddSurgeryDialog(
            onDismiss = { if (!isSurgicalSubmitting) showAddSurgeryDialog = false },
            onConfirm = { procName, age, facility, notes ->
                scope.launch {
                    val res = vm.addSurgery(procName, age, facility, notes)
                    if (res is AppResult.Success) {
                        showAddSurgeryDialog = false
                    }
                }
            }
        )
    }

    editingAllergy?.let { alg ->
        EditAllergyDialog(
            allergy = alg,
            isSubmitting = isAllergySubmitting,
            onDismiss = { if (!isAllergySubmitting) editingAllergy = null },
            onConfirm = { allergen, type, severity, reaction, onsetDate ->
                scope.launch {
                    val res = if (alg.id.isBlank()) {
                        vm.addAllergy(allergen, type, severity, reaction, onsetDate, catalogKey = alg.catalogKey)
                    } else {
                        vm.updateAllergy(alg.id, allergen, type, severity, reaction, onsetDate)
                    }
                    if (res is AppResult.Success) {
                        editingAllergy = null
                    }
                }
            }
        )
    }

    editingCondition?.let { cond ->
        EditConditionDialog(
            condition = cond,
            isSubmitting = isConditionSubmitting,
            onDismiss = { if (!isConditionSubmitting) editingCondition = null },
            onConfirm = { name, severity, notes, onsetDate ->
                scope.launch {
                    val res = if (cond.id.isBlank()) {
                        vm.addCondition(name, severity, notes, onsetDate, catalogKey = cond.catalogKey)
                    } else {
                        vm.updateCondition(cond.id, name, severity, notes, onsetDate)
                    }
                    if (res is AppResult.Success) {
                        editingCondition = null
                    }
                }
            }
        )
    }

    editingMedication?.let { med ->
        EditMedicationDialog(
            medication = med,
            isSubmitting = isMedicationSubmitting,
            onDismiss = { if (!isMedicationSubmitting) editingMedication = null },
            onConfirm = { name, dose, unit, route, frequency, indication, startDate, stopDate, status, notes ->
                scope.launch {
                    val res = if (med.id.isBlank()) {
                        vm.addMedication(name, dose, unit, route, frequency, indication, startDate, stopDate, status, notes, catalogKey = med.catalogKey)
                    } else {
                        vm.updateMedication(med.id, name, dose, unit, route, frequency, indication, startDate, stopDate, status, notes)
                    }
                    if (res is AppResult.Success) {
                        editingMedication = null
                    }
                }
            }
        )
    }

    editingPregnancy?.let { cond ->
        EditPregnancyDialog(
            condition = cond,
            isSubmitting = isConditionSubmitting,
            onDismiss = { if (!isConditionSubmitting) editingPregnancy = null },
            onConfirm = { onsetDate ->
                scope.launch {
                    val res = if (cond.id.isBlank()) {
                        vm.addCondition(
                            name = if (isArabic) "حمل" else "Pregnancy",
                            severity = "UNKNOWN",
                            notes = "",
                            onsetDate = onsetDate,
                            catalogKey = "pregnancy",
                            dateSource = if (onsetDate > 0L) "LMP" else null
                        )
                    } else {
                        vm.updateCondition(
                            id = cond.id,
                            name = cond.conditionName,
                            severity = cond.severity,
                            notes = cond.notes,
                            onsetDate = onsetDate,
                            dateSource = if (onsetDate > 0L) "LMP" else null
                        )
                    }
                    if (res is AppResult.Success) {
                        editingPregnancy = null
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddOtherItemSheet(
    section: MedicalHistorySection,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var name by remember { mutableStateOf("") }
    val title = when (section) {
        MedicalHistorySection.ALLERGY -> medHistL.add_other_allergy
        MedicalHistorySection.CONDITION -> medHistL.add_other_condition
        MedicalHistorySection.MEDICATION -> medHistL.add_other_medication
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.text
            )

            AOClinicTextField(
                value = name,
                onValueChange = { name = it },
                label = medHistL.name_asterisk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AOClinicButton(
                    onClick = onDismiss,
                    text = L.general.cancel,
                    variant = ButtonVariant.GHOST,
                    modifier = Modifier.weight(1f)
                )
                AOClinicButton(
                    onClick = { if (name.isNotBlank()) onSave(name.trim()) },
                    text = L.general.save,
                    variant = ButtonVariant.PRIMARY,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

private fun resolveAllergy(item: MedicalHistoryItem, allergies: List<PatientAllergyEntity>): PatientAllergyEntity? {
    val byKey = allergies.filter { !it.isDeleted && it.catalogKey == item.key }
    if (byKey.isNotEmpty()) {
        return byKey.firstOrNull { it.lifecycleState == "ACTIVE" } ?: byKey.maxByOrNull { it.updatedAt } ?: byKey.first()
    }
    val byName = allergies.filter { !it.isDeleted && (it.allergen.equals(item.key, true) || it.allergen.equals(item.labelEn, true) || it.allergen.equals(item.labelAr, true)) }
    return byName.firstOrNull { it.lifecycleState == "ACTIVE" } ?: byName.maxByOrNull { it.updatedAt } ?: byName.firstOrNull()
}

private fun resolveCondition(item: MedicalHistoryItem, conditions: List<PatientConditionEntity>): PatientConditionEntity? {
    val byKey = conditions.filter { !it.isDeleted && it.catalogKey == item.key }
    if (byKey.isNotEmpty()) {
        return byKey.firstOrNull { it.clinicalStatus == "ACTIVE" } ?: byKey.maxByOrNull { it.updatedAt } ?: byKey.first()
    }
    val byName = conditions.filter { !it.isDeleted && (it.conditionName.equals(item.key, true) || it.conditionName.equals(item.labelEn, true) || it.conditionName.equals(item.labelAr, true) || it.normalizedName.equals(item.key, true)) }
    return byName.firstOrNull { it.clinicalStatus == "ACTIVE" } ?: byName.maxByOrNull { it.updatedAt } ?: byName.firstOrNull()
}

private fun resolveMedication(item: MedicalHistoryItem, medications: List<PatientMedicationEntity>): PatientMedicationEntity? {
    val byKey = medications.filter { !it.isDeleted && it.catalogKey == item.key }
    if (byKey.isNotEmpty()) {
        return byKey.firstOrNull { isMedicationCurrent(it) } ?: byKey.maxByOrNull { it.updatedAt } ?: byKey.first()
    }
    val byName = medications.filter { !it.isDeleted && (it.medicationName.equals(item.key, true) || it.medicationName.equals(item.labelEn, true) || it.medicationName.equals(item.labelAr, true)) }
    return byName.firstOrNull { isMedicationCurrent(it) } ?: byKey.maxByOrNull { it.updatedAt } ?: byName.firstOrNull()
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
    showAllFormat: String,
    showLessText: String,
    onToggleAllergy: (MedicalHistoryItem, Boolean, PatientAllergyEntity?) -> Unit,
    onToggleCondition: (MedicalHistoryItem, Boolean, PatientConditionEntity?) -> Unit,
    onToggleMedication: (MedicalHistoryItem, Boolean, PatientMedicationEntity?) -> Unit,
    onAddOther: () -> Unit,
    onEditAllergy: (PatientAllergyEntity) -> Unit = {},
    onEditCondition: (PatientConditionEntity) -> Unit = {},
    onEditMedication: (PatientMedicationEntity) -> Unit = {},
    onVerifyAllergy: ((String) -> Unit)? = null,
    onRefuteAllergy: ((String) -> Unit)? = null,
    onVerifyCondition: ((String) -> Unit)? = null,
    onRefuteCondition: ((String) -> Unit)? = null,
    onResolveCondition: ((String) -> Unit)? = null
) {
    val medHistL = LocalStrings.current.medicalHistoryGroup
    var expanded by remember { mutableStateOf(false) }
    val pregnancyNames = setOf("pregnancy", "pregnant", "حامل", "حبلى", "حمل")

    // Header count computed from the same resolved list the switches use
    val activeCatalogCount = catalogItems.count { item ->
        when (section) {
            MedicalHistorySection.ALLERGY -> {
                val resolved = resolveAllergy(item, allergies)
                resolved != null && resolved.lifecycleState == "ACTIVE"
            }
            MedicalHistorySection.CONDITION -> {
                val resolved = resolveCondition(item, conditions)
                val isPregnancy = item.key == "pregnancy" || item.labelEn.trim().lowercase() in pregnancyNames || item.labelAr.trim().lowercase() in pregnancyNames
                resolved != null && resolved.clinicalStatus == "ACTIVE" && !isPregnancy
            }
            MedicalHistorySection.MEDICATION -> {
                val resolved = resolveMedication(item, medications)
                resolved != null && isMedicationCurrent(resolved)
            }
        }
    }

    val catalogKeys = catalogItems.flatMap { listOf(it.key.lowercase(), it.labelEn.lowercase(), it.labelAr.lowercase()) }.toSet()
    val customCount = when (section) {
        MedicalHistorySection.ALLERGY -> allergies.count { it.lifecycleState == "ACTIVE" && (it.catalogKey == null || it.catalogKey.lowercase() !in catalogKeys) && it.allergen.lowercase() !in catalogKeys }
        MedicalHistorySection.CONDITION -> conditions.count { it.clinicalStatus == "ACTIVE" && it.catalogKey != "pregnancy" && it.conditionName.trim().lowercase() !in pregnancyNames && it.normalizedName !in pregnancyNames && (it.catalogKey == null || it.catalogKey.lowercase() !in catalogKeys) && it.conditionName.lowercase() !in catalogKeys && it.normalizedName.lowercase() !in catalogKeys }
        MedicalHistorySection.MEDICATION -> medications.count { isMedicationCurrent(it) && (it.catalogKey == null || it.catalogKey.lowercase() !in catalogKeys) && it.medicationName.lowercase() !in catalogKeys }
    }

    val totalActiveCount = activeCatalogCount + customCount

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
                text = "$title ($totalActiveCount)",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = LocalAppColors.current.primary
            )

            HorizontalDivider(color = LocalAppColors.current.outline.copy(alpha = 0.5f))

            // Catalog Items (Filtered if collapsed)
            catalogItems.forEach { item ->
                when (section) {
                    MedicalHistorySection.ALLERGY -> {
                        val existing = resolveAllergy(item, allergies)
                        val isChecked = existing != null && existing.lifecycleState == "ACTIVE"
                        val onsetYear = existing?.takeIf { isChecked && it.onsetDate > 0L }?.let { SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(it.onsetDate)) }
                        val severity = existing?.takeIf { isChecked }?.severity?.takeIf { it != "UNKNOWN" && it.isNotBlank() }
                        val reaction = existing?.takeIf { isChecked }?.reactionDescription?.takeIf { it.isNotBlank() }

                        if (expanded || isChecked) {
                            CatalogRow(
                                label = if (isArabic) item.labelAr else item.labelEn,
                                isChecked = isChecked,
                                onsetYear = onsetYear,
                                severity = severity,
                                secondaryText = reaction,
                                canEdit = canEdit,
                                onCheckedChange = { enable -> onToggleAllergy(item, enable, existing) },
                                onRowClick = if (existing != null && isChecked) { { onEditAllergy(existing) } } else null,
                                verificationState = existing?.verificationState,
                                onVerify = { existing?.let { onVerifyAllergy?.invoke(it.id) } },
                                onRefute = { existing?.let { onRefuteAllergy?.invoke(it.id) } }
                            )
                        }
                    }

                    MedicalHistorySection.CONDITION -> {
                        val existing = resolveCondition(item, conditions)
                        val isChecked = existing != null && existing.clinicalStatus == "ACTIVE"
                        val onsetYear = existing?.takeIf { isChecked && it.onsetDate > 0L }?.let { SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(it.onsetDate)) }
                        val severity = existing?.takeIf { isChecked }?.severity?.takeIf { it != "UNKNOWN" && it.isNotBlank() }
                        val notes = existing?.takeIf { isChecked }?.notes?.takeIf { it.isNotBlank() }

                        if (expanded || isChecked) {
                            CatalogRow(
                                label = if (isArabic) item.labelAr else item.labelEn,
                                isChecked = isChecked,
                                onsetYear = onsetYear,
                                severity = severity,
                                secondaryText = notes,
                                canEdit = canEdit,
                                onCheckedChange = { enable -> onToggleCondition(item, enable, existing) },
                                onRowClick = if (existing != null && isChecked) { { onEditCondition(existing) } } else null,
                                verificationStatus = existing?.verificationStatus,
                                onVerify = { existing?.let { onVerifyCondition?.invoke(it.id) } },
                                onRefute = { existing?.let { onRefuteCondition?.invoke(it.id) } },
                                onResolve = { existing?.let { onResolveCondition?.invoke(it.id) } }
                            )
                        }
                    }

                    MedicalHistorySection.MEDICATION -> {
                        val existing = resolveMedication(item, medications)
                        val isChecked = existing != null && isMedicationCurrent(existing)
                        val doseUnit = existing?.takeIf { isChecked }?.let { med ->
                            listOfNotNull(med.dose.takeIf { it.isNotBlank() }, med.unit.takeIf { it.isNotBlank() }).joinToString(" ").takeIf { it.isNotBlank() }
                        }
                        val doseFreqLine = existing?.takeIf { isChecked }?.let { med ->
                            listOfNotNull(doseUnit, med.frequency.takeIf { it.isNotBlank() }).joinToString(" · ").takeIf { it.isNotBlank() }
                        }
                        val secText = existing?.takeIf { isChecked }?.let { med ->
                            listOfNotNull(doseFreqLine, med.indication.takeIf { it.isNotBlank() }).joinToString(" · ").takeIf { it.isNotBlank() }
                        }

                        if (expanded || isChecked) {
                            CatalogRow(
                                label = if (isArabic) item.labelAr else item.labelEn,
                                isChecked = isChecked,
                                secondaryText = secText,
                                canEdit = canEdit,
                                onCheckedChange = { enable -> onToggleMedication(item, enable, existing) },
                                onRowClick = if (existing != null && isChecked) { { onEditMedication(existing) } } else null
                            )
                        }
                    }
                }
            }

            // Custom Recorded Items (Not in Catalog)
            when (section) {
                MedicalHistorySection.ALLERGY -> {
                    val customAllergies = allergies.filter { it.lifecycleState == "ACTIVE" && (it.catalogKey == null || it.catalogKey.lowercase() !in catalogKeys) && it.allergen.lowercase() !in catalogKeys }
                    customAllergies.forEach { alg ->
                        val onsetYear = if (alg.onsetDate > 0L) SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(alg.onsetDate)) else null
                        val severity = alg.severity.takeIf { it != "UNKNOWN" && it.isNotBlank() }
                        val reaction = alg.reactionDescription.takeIf { it.isNotBlank() }
                        CustomRow(
                            label = alg.allergen,
                            addedPillText = addedPillText,
                            onsetYear = onsetYear,
                            severity = severity,
                            secondaryText = reaction,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleAllergy(MedicalHistoryItem(alg.allergen, alg.allergen, alg.allergen, MedicalHistorySection.ALLERGY, MedicalHistoryAllergyType.DRUG), enable, alg) },
                            onRowClick = { onEditAllergy(alg) },
                            verificationState = alg.verificationState,
                            onVerify = { onVerifyAllergy?.invoke(alg.id) },
                            onRefute = { onRefuteAllergy?.invoke(alg.id) }
                        )
                    }
                }

                MedicalHistorySection.CONDITION -> {
                    val customConditions = conditions.filter {
                        it.clinicalStatus == "ACTIVE" &&
                        it.catalogKey != "pregnancy" &&
                        it.conditionName.trim().lowercase() !in pregnancyNames &&
                        it.normalizedName !in pregnancyNames &&
                        (it.catalogKey == null || it.catalogKey.lowercase() !in catalogKeys) &&
                        it.conditionName.lowercase() !in catalogKeys &&
                        it.normalizedName.lowercase() !in catalogKeys
                    }
                    customConditions.forEach { cond ->
                        val onsetYear = if (cond.onsetDate > 0L) SimpleDateFormat("yyyy", Locale.ENGLISH).format(Date(cond.onsetDate)) else null
                        val severity = cond.severity.takeIf { it != "UNKNOWN" && it.isNotBlank() }
                        val notes = cond.notes.takeIf { it.isNotBlank() }
                        CustomRow(
                            label = cond.conditionName,
                            addedPillText = addedPillText,
                            onsetYear = onsetYear,
                            severity = severity,
                            secondaryText = notes,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleCondition(MedicalHistoryItem(cond.conditionName, cond.conditionName, cond.conditionName, MedicalHistorySection.CONDITION), enable, cond) },
                            onRowClick = { onEditCondition(cond) },
                            verificationStatus = cond.verificationStatus,
                            onVerify = { onVerifyCondition?.invoke(cond.id) },
                            onRefute = { onRefuteCondition?.invoke(cond.id) },
                            onResolve = { onResolveCondition?.invoke(cond.id) }
                        )
                    }
                }

                MedicalHistorySection.MEDICATION -> {
                    val customMedications = medications.filter { isMedicationCurrent(it) && (it.catalogKey == null || it.catalogKey.lowercase() !in catalogKeys) && it.medicationName.lowercase() !in catalogKeys }
                    customMedications.forEach { med ->
                        val doseUnit = listOfNotNull(med.dose.takeIf { it.isNotBlank() }, med.unit.takeIf { it.isNotBlank() }).joinToString(" ").takeIf { it.isNotBlank() }
                        val doseFreqLine = listOfNotNull(doseUnit, med.frequency.takeIf { it.isNotBlank() }).joinToString(" · ").takeIf { it.isNotBlank() }
                        val secText = listOfNotNull(doseFreqLine, med.indication.takeIf { it.isNotBlank() }).joinToString(" · ").takeIf { it.isNotBlank() }
                        CustomRow(
                            label = med.medicationName,
                            addedPillText = addedPillText,
                            secondaryText = secText,
                            canEdit = canEdit,
                            onCheckedChange = { enable -> onToggleMedication(MedicalHistoryItem(med.medicationName, med.medicationName, med.medicationName, MedicalHistorySection.MEDICATION), enable, med) },
                            onRowClick = { onEditMedication(med) }
                        )
                    }
                }
            }

            // Dashed "+ Other" Row (keeping one plus by removing leading + from text since icon provides plus)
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

            // Show all / Less Expander Button
            val itemsNotShown = catalogItems.size - activeCatalogCount
            if (expanded || itemsNotShown > 0) {
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = if (expanded) showLessText else String.format(Locale.getDefault(), showAllFormat, itemsNotShown),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalAppColors.current.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun CatalogRow(
    label: String,
    isChecked: Boolean,
    severity: String? = null,
    onsetYear: String? = null,
    secondaryText: String? = null,
    canEdit: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: (() -> Unit)? = null,
    verificationState: String? = null,
    verificationStatus: String? = null,
    onVerify: (() -> Unit)? = null,
    onRefute: (() -> Unit)? = null,
    onResolve: (() -> Unit)? = null
) {
    val clickableModifier = if (isChecked && canEdit && onRowClick != null) {
        Modifier.clickable { onRowClick() }
    } else Modifier

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier)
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
            if (isChecked) {
                val validSeverity = severity?.takeIf { it.isNotBlank() && it != "UNKNOWN" }
                val validOnset = onsetYear?.takeIf { it.isNotBlank() }
                val validSecondary = secondaryText?.takeIf { it.isNotBlank() }

                if (validSeverity != null || validOnset != null || validSecondary != null) {
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        validOnset?.let { onset ->
                            Text(
                                text = onset,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.textMuted
                            )
                        }
                        validSeverity?.let { sev ->
                            val chipColor = when (sev) {
                                "SEVERE" -> LocalAppColors.current.danger
                                "MODERATE" -> LocalAppColors.current.warning
                                else -> LocalAppColors.current.primary
                            }
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = chipColor.copy(alpha = 0.12f),
                                border = BorderStroke(0.5.dp, chipColor.copy(alpha = 0.3f))
                            ) {
                                Text(
                                    text = formatSeverity(sev, LocalStrings.current.medicalHistoryGroup),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = chipColor,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                        validSecondary?.let { sec ->
                            Text(
                                text = sec,
                                fontSize = 11.sp,
                                color = LocalAppColors.current.textMuted
                            )
                        }
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val medHistL = LocalStrings.current.medicalHistoryGroup
            val vState = verificationState ?: verificationStatus
            if (isChecked && vState != null) {
                if (vState == "CONFIRMED") {
                    StatusBadge(BadgeStyle.DONE, translateState(vState, medHistL))
                } else if (vState == "REFUTED") {
                    StatusBadge(BadgeStyle.CANCELLED, translateState(vState, medHistL))
                } else {
                    if (canEdit) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(
                                onClick = { onVerify?.invoke() },
                                contentPadding = PaddingValues(4.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text(medHistL.verify, fontSize = 10.sp, color = LocalAppColors.current.success)
                            }
                            TextButton(
                                onClick = { onRefute?.invoke() },
                                contentPadding = PaddingValues(4.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text(medHistL.refute, fontSize = 10.sp, color = LocalAppColors.current.danger)
                            }
                            if (onResolve != null) {
                                TextButton(
                                    onClick = { onResolve?.invoke() },
                                    contentPadding = PaddingValues(4.dp),
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Text(medHistL.resolve, fontSize = 10.sp, color = LocalAppColors.current.success)
                                }
                            }
                        }
                    } else {
                        StatusBadge(BadgeStyle.WARNING, translateState(vState, medHistL))
                    }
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
}

@Composable
private fun CustomRow(
    label: String,
    addedPillText: String,
    severity: String? = null,
    onsetYear: String? = null,
    secondaryText: String? = null,
    canEdit: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onRowClick: (() -> Unit)? = null,
    verificationState: String? = null,
    verificationStatus: String? = null,
    onVerify: (() -> Unit)? = null,
    onRefute: (() -> Unit)? = null,
    onResolve: (() -> Unit)? = null
) {
    val clickableModifier = if (canEdit && onRowClick != null) {
        Modifier.clickable { onRowClick() }
    } else Modifier

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickableModifier)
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

            val validSeverity = severity?.takeIf { it.isNotBlank() && it != "UNKNOWN" }
            val validOnset = onsetYear?.takeIf { it.isNotBlank() }
            val validSecondary = secondaryText?.takeIf { it.isNotBlank() }

            if (validSeverity != null || validOnset != null || validSecondary != null) {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    validOnset?.let { onset ->
                        Text(
                            text = onset,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = LocalAppColors.current.textMuted
                        )
                    }
                    validSeverity?.let { sev ->
                        val chipColor = when (sev) {
                            "SEVERE" -> LocalAppColors.current.danger
                            "MODERATE" -> LocalAppColors.current.warning
                            else -> LocalAppColors.current.primary
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = chipColor.copy(alpha = 0.12f),
                            border = BorderStroke(0.5.dp, chipColor.copy(alpha = 0.3f))
                        ) {
                            Text(
                                text = formatSeverity(sev, LocalStrings.current.medicalHistoryGroup),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = chipColor,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }
                    }
                    validSecondary?.let { sec ->
                        Text(
                            text = sec,
                            fontSize = 11.sp,
                            color = LocalAppColors.current.textMuted
                        )
                    }
                }
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val medHistL = LocalStrings.current.medicalHistoryGroup
            val vState = verificationState ?: verificationStatus
            if (vState != null) {
                if (vState == "CONFIRMED") {
                    StatusBadge(BadgeStyle.DONE, translateState(vState, medHistL))
                } else if (vState == "REFUTED") {
                    StatusBadge(BadgeStyle.CANCELLED, translateState(vState, medHistL))
                } else {
                    if (canEdit) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            TextButton(
                                onClick = { onVerify?.invoke() },
                                contentPadding = PaddingValues(4.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text(medHistL.verify, fontSize = 10.sp, color = LocalAppColors.current.success)
                            }
                            TextButton(
                                onClick = { onRefute?.invoke() },
                                contentPadding = PaddingValues(4.dp),
                                modifier = Modifier.height(24.dp)
                            ) {
                                Text(medHistL.refute, fontSize = 10.sp, color = LocalAppColors.current.danger)
                            }
                            if (onResolve != null) {
                                TextButton(
                                    onClick = { onResolve?.invoke() },
                                    contentPadding = PaddingValues(4.dp),
                                    modifier = Modifier.height(24.dp)
                                ) {
                                    Text(medHistL.resolve, fontSize = 10.sp, color = LocalAppColors.current.success)
                                }
                            }
                        }
                    } else {
                        StatusBadge(BadgeStyle.WARNING, translateState(vState, medHistL))
                    }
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
}

private fun translateState(state: String, medHistL: MedicalHistoryStrings): String {
    return when (state.uppercase()) {
        "ACTIVE" -> medHistL.state_active
        "INACTIVE" -> medHistL.state_inactive
        "REFUTED" -> medHistL.state_refuted
        "RESOLVED" -> medHistL.state_resolved
        "MITIGATED" -> medHistL.state_mitigated
        "CLEARED" -> medHistL.state_cleared
        "UNVERIFIED" -> medHistL.state_unverified
        "CONFIRMED" -> medHistL.state_confirmed
        "PROVISIONAL" -> medHistL.state_provisional
        "ENTERED_IN_ERROR", "ERROR" -> medHistL.state_error
        "STOPPED" -> medHistL.state_stopped
        "COMPLETED" -> medHistL.state_completed
        "ON_HOLD" -> medHistL.state_on_hold
        "SEVERE" -> medHistL.severity_severe
        "MODERATE" -> medHistL.severity_moderate
        "MILD" -> medHistL.severity_mild
        else -> state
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
    val medHistL = strings.medicalHistoryGroup
    val patientL = strings.patientGroup
    val yesText = medHistL.yes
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
            if (patient.medicalHistory.isNotBlank()) {
                OldRecordRow(label = patientL.medical_history, value = patient.medicalHistory)
            }
            if (patient.chronicMeds.isNotBlank()) {
                OldRecordRow(label = patientL.current_meds, value = patient.chronicMeds)
            }
            if (patient.surgicalHistory.isNotBlank()) {
                OldRecordRow(label = medHistL.surgical_history, value = patient.surgicalHistory)
            }
            if (patient.forbiddenDrugs.isNotBlank()) {
                OldRecordRow(label = patientL.forbidden_drugs, value = patient.forbiddenDrugs)
            }
            if (patient.otherChronicConditions.isNotBlank()) {
                OldRecordRow(label = medHistL.other_conditions, value = patient.otherChronicConditions)
            }
            if (patient.hasHeartDisease) OldRecordRow(label = medHistL.heart_disease, value = yesText)
            if (patient.hasDiabetes) OldRecordRow(label = medHistL.diabetes, value = yesText)
            if (patient.hasAllergy) OldRecordRow(label = medHistL.allergies, value = yesText)
            if (patient.isOnBloodThinners) OldRecordRow(label = medHistL.bleeding_disorders, value = yesText)
            if (patient.hasHepatitis) OldRecordRow(label = medHistL.hepatitis, value = yesText)
            if (patient.hasPregnancy) OldRecordRow(label = medHistL.pregnancy, value = yesText)
        }
    }
}
