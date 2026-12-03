package com.aoclinic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.system.UserRole
import com.aoclinic.domain.model.v2.PatientGender
import com.aoclinic.domain.model.v2.genderFromStored

@Composable
fun PatientFormScreen(
    mode: PatientFormMode,
    patientId: String? = null,
    onBack: () -> Unit,
    onSaveAndVisit: ((String) -> Unit)? = null
) {
    val vm: PatientsVm = hiltViewModel()
    val uiState by vm.formState.collectAsState()
    val canEditClinical by vm.canEditClinical.collectAsState()
    
    val L = LocalStrings.current
    val navigateToVisit by vm.navigateToVisitAfterSave.collectAsState()

    // Form States
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(PatientGender.MALE) }
    var medicalHistory by remember { mutableStateOf("") }
    var chronicMeds by remember { mutableStateOf("") }
    var forbiddenDrugs by remember { mutableStateOf("") }
    var familyId by remember { mutableStateOf("") }
    
    // Smart Family Linker states
    var relativeSearchQuery by remember { mutableStateOf("") }
    val relativeSearchResults by vm.searchRelatives(relativeSearchQuery).collectAsState(initial = emptyList())
    
    var hasHeartDisease by remember { mutableStateOf(false) }
    var hasDiabetes by remember { mutableStateOf(false) }
    var hasAllergy by remember { mutableStateOf(false) }
    var isOnBloodThinners by remember { mutableStateOf(false) }
    var hasHepatitis by remember { mutableStateOf(false) }
    var hasPregnancy by remember { mutableStateOf(false) }
    
    var showMedicalHistory by remember { mutableStateOf(false) }

    // Load Data for Edit Mode
    LaunchedEffect(patientId) {
        vm.loadPatient(patientId)
    }

    LaunchedEffect(uiState.initialPatient) {
        uiState.initialPatient?.let { p ->
            name = p.name
            age = p.age.toString()
            phone = p.phone
            address = p.address
            gender = genderFromStored(p.gender)
            medicalHistory = p.medicalHistory
            chronicMeds = p.chronicMeds
            forbiddenDrugs = p.forbiddenDrugs
            familyId = p.familyId ?: ""
            hasHeartDisease = p.hasHeartDisease
            hasDiabetes = p.hasDiabetes
            hasAllergy = p.hasAllergy
            isOnBloodThinners = p.isOnBloodThinners
            hasHepatitis = p.hasHepatitis
            hasPregnancy = p.hasPregnancy
        }
    }

    LaunchedEffect(uiState.saveSuccessPatientId) {
        uiState.saveSuccessPatientId?.let { id ->
            if (navigateToVisit && onSaveAndVisit != null) {
                vm.resetNavigation()
                onSaveAndVisit(id)
            } else {
                vm.resetNavigation()
                onBack()
            }
            vm.resetFormSuccess()
        }
    }

    if (uiState.isLoading) {
        Box(Modifier.fillMaxSize().background(Ink), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Cyan)
        }
        return
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            DetailTopBar(
                title = if (mode == PatientFormMode.ADD) "New Patient" else "Edit Patient",
                onBack = onBack
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 2. AVATAR SECTION
            item {
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.linearGradient(listOf(Cyan, Purple))),
                    contentAlignment = Alignment.Center
                ) {
                    val initials = name.split(" ")
                        .filter { it.isNotBlank() }
                        .take(2)
                        .map { it.first().uppercase() }
                        .joinToString("")
                    Text(
                        text = initials,
                        color = Color.Black,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            // 3. BASIC INFO SECTION
            item {
                AOClinicCard(containerColor = Layer1) {
                    Text(
                        text = "Basic Information",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        modifier = Modifier.padding(bottom = 16.dp)
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        SmartTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = L.patient,
                            leadingIcon = { Icon(Icons.Rounded.Person, null, tint = Cyan) }
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SmartTextField(
                                value = age,
                                onValueChange = { age = it },
                                label = L.age,
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            
                            // Gender selector
                            Row(
                                modifier = Modifier
                                    .weight(1.5f)
                                    .height(56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Layer2)
                                    .padding(4.dp)
                            ) {
                                listOf(PatientGender.MALE to L.male, PatientGender.FEMALE to L.female).forEach { (g, label) ->
                                    val isSelected = gender == g
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) Cyan else Color.Transparent)
                                            .clickable { gender = g },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isSelected) Color.Black else TextSecondary,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    }
                                }
                            }
                        }

                        SmartTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = L.phone,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            leadingIcon = { Icon(Icons.Rounded.Phone, null, tint = Cyan) }
                        )

                        SmartTextField(
                            value = address,
                            onValueChange = { address = it },
                            label = L.address,
                            leadingIcon = { Icon(Icons.Rounded.LocationOn, null, tint = Cyan) }
                        )

                        // Smart Family Linker
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (uiState.selectedRelative != null) {
                                AOClinicCard(containerColor = Layer2) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.Group, null, tint = Cyan, modifier = Modifier.size(20.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Column {
                                                Text(text = "Linked to Family of:", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                                Text(text = uiState.selectedRelative!!.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                                            }
                                        }
                                        IconButton(onClick = { vm.selectRelative(null) }) {
                                            Icon(Icons.Rounded.Close, null, tint = AOColors.Error, modifier = Modifier.size(20.dp))
                                        }
                                    }
                                }
                            } else {
                                SmartTextField(
                                    value = relativeSearchQuery,
                                    onValueChange = { relativeSearchQuery = it },
                                    label = L.family_id,
                                    leadingIcon = { Icon(Icons.Rounded.Group, null, tint = Cyan) }
                                )

                                if (relativeSearchQuery.isNotBlank() && relativeSearchResults.isNotEmpty()) {
                                    AOClinicCard(containerColor = Layer2) {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            relativeSearchResults.take(3).forEach { p ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { 
                                                            vm.selectRelative(p)
                                                            relativeSearchQuery = ""
                                                        }
                                                        .padding(vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(Icons.Rounded.Person, null, tint = TextTertiary, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(8.dp))
                                                    Text(text = p.name, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. MEDICAL HISTORY SECTION
            if (canEditClinical) {
                item {
                    AOClinicCard(containerColor = Layer1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMedicalHistory = !showMedicalHistory },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Medical History",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Icon(
                            if (showMedicalHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            null,
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = showMedicalHistory) {
                        Column(
                            modifier = Modifier.padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Chronic Disease Toggles
                            AOClinicCard(containerColor = Layer2) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    MedicalToggle(L.heart, hasHeartDisease, Icons.Rounded.Favorite, AOColors.Error) { hasHeartDisease = it }
                                    MedicalToggle(L.diabetes, hasDiabetes, Icons.Rounded.Bloodtype, AOColors.Gold) { hasDiabetes = it }
                                    MedicalToggle(L.allergy, hasAllergy, Icons.Rounded.Warning, AOColors.Gold) { hasAllergy = it }
                                    MedicalToggle(L.thinners, isOnBloodThinners, Icons.Rounded.Opacity, AOColors.Error) { isOnBloodThinners = it }
                                    MedicalToggle(L.hepatitis, hasHepatitis, Icons.Rounded.Coronavirus, AOColors.Error) { hasHepatitis = it }
                                    if (gender == PatientGender.FEMALE) {
                                        MedicalToggle(L.pregnancy, hasPregnancy, Icons.Rounded.ChildFriendly, AOColors.AccentPurple) { hasPregnancy = it }
                                    }
                                }
                            }

                            SmartTextField(
                                value = medicalHistory,
                                onValueChange = { medicalHistory = it },
                                label = "Medical Notes (Free Text)",
                                minLines = 2
                            )
                            SmartTextField(
                                value = chronicMeds,
                                onValueChange = { chronicMeds = it },
                                label = "Current medications",
                                minLines = 2
                            )
                            SmartTextField(
                                value = forbiddenDrugs,
                                onValueChange = { forbiddenDrugs = it },
                                label = "Allergies / Forbidden drugs",
                                minLines = 2
                            )
                        }
                    }
                }
              }
            }

            // 5. SAVE BUTTONS
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (uiState.error != null) {
                        Text(
                            text = uiState.error!!,
                            color = Red,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    AOClinicButton(
                        text = L.save,
                        variant = ButtonVariant.PRIMARY,
                        loading = uiState.isSaving,
                        onClick = {
                            vm.savePatient(
                                mode, name, age, phone, address, gender.name,
                                medicalHistory, chronicMeds, forbiddenDrugs,
                                familyId.takeIf { it.isNotBlank() },
                                hasHeartDisease, hasDiabetes, hasAllergy,
                                isOnBloodThinners, hasHepatitis, hasPregnancy,
                                startVisit = false
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (mode == PatientFormMode.ADD && onSaveAndVisit != null) {
                        AOClinicButton(
                            text = "Save & Start Visit",
                            variant = ButtonVariant.SUCCESS,
                            loading = uiState.isSaving,
                            onClick = {
                                vm.savePatient(
                                    mode, name, age, phone, address, gender.name,
                                    medicalHistory, chronicMeds, forbiddenDrugs,
                                    familyId.takeIf { it.isNotBlank() },
                                    hasHeartDisease, hasDiabetes, hasAllergy,
                                    isOnBloodThinners, hasHepatitis, hasPregnancy,
                                    startVisit = true
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MedicalToggle(
    label: String,
    checked: Boolean,
    icon: ImageVector,
    color: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = if (checked) color else TextTertiary, modifier = Modifier.size(20.dp))
            Text(text = label, color = if (checked) TextPrimary else TextSecondary, style = MaterialTheme.typography.bodyMedium)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = color,
                checkedTrackColor = color.copy(alpha = 0.3f),
                uncheckedThumbColor = Color.Gray,
                uncheckedTrackColor = Color.DarkGray
            )
        )
    }
}
