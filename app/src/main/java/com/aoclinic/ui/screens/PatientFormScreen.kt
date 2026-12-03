package com.aoclinic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*
import com.aoclinic.domain.model.v2.PatientGender
import com.aoclinic.domain.model.v2.genderFromStored
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientFormScreen(
    mode: PatientFormMode,
    patientId: String? = null,
    onBack: () -> Unit,
    onSaveAndVisit: ((String) -> Unit)? = null,
    onOpenPatient: ((String) -> Unit)? = null
) {
    val vm: PatientsVm = hiltViewModel()
    val uiState by vm.formState.collectAsState()
    val canEditClinical by vm.canEditClinical.collectAsState()
    val scope = rememberCoroutineScope()

    val strings = LocalStrings.current
    val L = strings.patientGroup
    val generalL = strings.general
    val medL = strings.medicalGroup
    val colors = LocalAppColors.current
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

    // Validation Errors
    var nameError by remember { mutableStateOf<String?>(null) }
    var ageError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var addressError by remember { mutableStateOf<String?>(null) }

    // Duplicate Phone Dialog States
    var duplicatePatient by remember { mutableStateOf<PatientEntity?>(null) }
    var showRelationDialog by remember { mutableStateOf(false) }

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
        AoScreenContainer {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.primary)
            }
        }
        return
    }

    val executeSave = { startVisit: Boolean ->
        vm.savePatient(
            mode, name, age, phone, address, gender.name,
            medicalHistory, chronicMeds, forbiddenDrugs,
            familyId.takeIf { it.isNotBlank() },
            hasHeartDisease, hasDiabetes, hasAllergy,
            isOnBloodThinners, hasHepatitis, hasPregnancy,
            startVisit = startVisit
        )
    }

    val handleSaveClick = { startVisit: Boolean ->
        val validation = validatePatientForm(name, age, phone, address)
        nameError = validation.nameError
        ageError = validation.ageError
        phoneError = validation.phoneError
        addressError = validation.addressError

        if (validation.isValid) {
            scope.launch {
                val duplicate = if (mode == PatientFormMode.ADD) vm.findDuplicatePhone(phone, patientId) else null
                if (duplicate != null) {
                    duplicatePatient = duplicate
                } else {
                    executeSave(startVisit)
                }
            }
        }
    }

    AoScreenContainer {
        Scaffold(
            containerColor = colors.background,
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = if (mode == PatientFormMode.ADD) strings.dashboard.new_patient else generalL.edit,
                            style = AoTitleStyle,
                            fontWeight = FontWeight.Bold,
                            color = colors.text
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = generalL.back, tint = colors.text)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surface)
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
                            .background(colors.surfaceAlt),
                        contentAlignment = Alignment.Center
                    ) {
                        val initials = name.split(" ")
                            .filter { it.isNotBlank() }
                            .take(2)
                            .map { it.first().uppercase() }
                            .joinToString("")
                        Text(
                            text = initials.ifBlank { "?" },
                            color = colors.primary,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }

                // 3. BASIC INFO SECTION
                item {
                    AoCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Text(
                                text = L.basic_info,
                                style = AoSectionStyle,
                                fontWeight = FontWeight.Bold,
                                color = colors.text
                            )

                            AoTextField(
                                value = name,
                                onValueChange = { name = it; nameError = null },
                                label = L.patient,
                                isError = nameError != null,
                                supportingText = nameError,
                                leadingIcon = { Icon(Icons.Rounded.Person, null, tint = colors.primary) }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AoTextField(
                                    value = age,
                                    onValueChange = { age = it; ageError = null },
                                    label = L.age,
                                    isError = ageError != null,
                                    supportingText = ageError,
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                                )

                                // Gender selector (S2g handling)
                                Column(modifier = Modifier.weight(1.5f)) {
                                    Text(
                                        text = L.gender,
                                        style = AoLabelStyle,
                                        color = colors.textMuted,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .clip(AoTheme.shapes.input)
                                            .background(colors.surfaceAlt)
                                            .padding(4.dp)
                                    ) {
                                        listOf(PatientGender.MALE to L.male, PatientGender.FEMALE to L.female).forEach { (g, label) ->
                                            val isSelected = gender == g
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(if (isSelected) colors.primary else Color.Transparent)
                                                    .clickable { gender = g },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    text = label,
                                                    style = AoCaptionStyle,
                                                    color = if (isSelected) colors.onPrimary else colors.text,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            AoTextField(
                                value = phone,
                                onValueChange = { phone = it; phoneError = null },
                                label = L.phone,
                                isError = phoneError != null,
                                supportingText = phoneError,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                leadingIcon = { Icon(Icons.Rounded.Phone, null, tint = colors.primary) }
                            )

                            AoTextField(
                                value = address,
                                onValueChange = { address = it; addressError = null },
                                label = L.address,
                                isError = addressError != null,
                                supportingText = addressError,
                                leadingIcon = { Icon(Icons.Rounded.LocationOn, null, tint = colors.primary) }
                            )

                            // Smart Family Linker
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (uiState.selectedRelative != null) {
                                    Surface(
                                        color = colors.surfaceAlt,
                                        shape = AoTheme.shapes.card,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Rounded.Group, null, tint = colors.primary, modifier = Modifier.size(20.dp))
                                                Spacer(Modifier.width(8.dp))
                                                Column {
                                                    Text(text = "Linked to Family:", style = AoCaptionStyle, color = colors.textMuted)
                                                    Text(text = uiState.selectedRelative!!.name, style = AoBodyStyle, fontWeight = FontWeight.Bold, color = colors.text)
                                                }
                                            }
                                            IconButton(onClick = { vm.selectRelative(null) }) {
                                                Icon(Icons.Rounded.Close, null, tint = colors.danger, modifier = Modifier.size(20.dp))
                                            }
                                        }
                                    }
                                } else {
                                    AoTextField(
                                        value = relativeSearchQuery,
                                        onValueChange = { relativeSearchQuery = it },
                                        label = L.family_id,
                                        leadingIcon = { Icon(Icons.Rounded.Group, null, tint = colors.primary) }
                                    )

                                    if (relativeSearchQuery.isNotBlank() && relativeSearchResults.isNotEmpty()) {
                                        Surface(
                                            color = colors.surfaceAlt,
                                            shape = AoTheme.shapes.card,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(8.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                relativeSearchResults.take(3).forEach { p ->
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .clickable {
                                                                vm.selectRelative(p)
                                                                relativeSearchQuery = ""
                                                            }
                                                            .padding(8.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(Icons.Rounded.Person, null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(8.dp))
                                                        Text(text = p.name, style = AoBodyStyle, color = colors.text)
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
                        AoCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showMedicalHistory = !showMedicalHistory },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = L.medical_history,
                                        style = AoSectionStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.text
                                    )
                                    Icon(
                                        if (showMedicalHistory) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                        null,
                                        tint = colors.textMuted
                                    )
                                }

                                AnimatedVisibility(visible = showMedicalHistory) {
                                    Column(
                                        modifier = Modifier.padding(top = 16.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        Surface(
                                            color = colors.surfaceAlt,
                                            shape = AoTheme.shapes.card,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp)
                                            ) {
                                                MedicalToggle(medL.heart, hasHeartDisease, Icons.Rounded.Favorite, colors.danger) { hasHeartDisease = it }
                                                MedicalToggle(medL.diabetes, hasDiabetes, Icons.Rounded.Bloodtype, colors.warning) { hasDiabetes = it }
                                                MedicalToggle(medL.allergy, hasAllergy, Icons.Rounded.Warning, colors.warning) { hasAllergy = it }
                                                MedicalToggle(medL.thinners, isOnBloodThinners, Icons.Rounded.Opacity, colors.danger) { isOnBloodThinners = it }
                                                MedicalToggle(medL.hepatitis, hasHepatitis, Icons.Rounded.Coronavirus, colors.danger) { hasHepatitis = it }
                                                if (gender == PatientGender.FEMALE) {
                                                    MedicalToggle(medL.pregnancy, hasPregnancy, Icons.Rounded.ChildFriendly, colors.primary) { hasPregnancy = it }
                                                }
                                            }
                                        }

                                        AoTextField(
                                            value = medicalHistory,
                                            onValueChange = { medicalHistory = it },
                                            label = L.medical_notes,
                                            singleLine = false
                                        )
                                        AoTextField(
                                            value = chronicMeds,
                                            onValueChange = { chronicMeds = it },
                                            label = L.current_meds,
                                            singleLine = false
                                        )
                                        AoTextField(
                                            value = forbiddenDrugs,
                                            onValueChange = { forbiddenDrugs = it },
                                            label = L.forbidden_drugs,
                                            singleLine = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. SAVE BUTTONS
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (uiState.error != null) {
                            Text(
                                text = uiState.error!!,
                                color = colors.danger,
                                style = AoCaptionStyle,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }

                        AoButton(
                            text = generalL.save,
                            style = AoButtonStyle.Primary,
                            onClick = { handleSaveClick(false) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        if (mode == PatientFormMode.ADD && onSaveAndVisit != null) {
                            AoButton(
                                text = L.save_and_visit,
                                style = AoButtonStyle.Secondary,
                                onClick = { handleSaveClick(true) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Duplicate Phone Dialog
        duplicatePatient?.let { dup ->
            AlertDialog(
                onDismissRequest = { duplicatePatient = null },
                title = { Text(L.duplicate_phone_title) },
                text = { Text("The phone is already registered to ${dup.name}.") },
                confirmButton = {
                    TextButton(onClick = {
                        duplicatePatient = null
                        showRelationDialog = true
                    }) {
                        Text(L.continue_as_another, color = colors.primary)
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            val id = dup.id
                            duplicatePatient = null
                            onOpenPatient?.invoke(id) ?: onBack()
                        }) {
                            Text(L.open_existing_file, color = colors.primary)
                        }
                        TextButton(onClick = { duplicatePatient = null }) {
                            Text(generalL.cancel)
                        }
                    }
                }
            )
        }

        // Relation Dialog
        if (showRelationDialog && duplicatePatient != null) {
            val relations = if (gender == PatientGender.MALE) {
                listOf(L.relation_father, L.relation_brother, L.relation_son, L.relation_uncle, L.relation_grandfather, L.relation_other)
            } else {
                listOf(L.relation_mother, L.relation_sister, L.relation_daughter, L.relation_aunt, L.relation_grandmother, L.relation_other)
            }
            AlertDialog(
                onDismissRequest = { showRelationDialog = false; duplicatePatient = null },
                title = { Text(L.select_relation) },
                text = {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(relations) { rel ->
                            TextButton(
                                onClick = {
                                    vm.selectRelative(duplicatePatient)
                                    showRelationDialog = false
                                    duplicatePatient = null
                                    executeSave(false)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(rel, style = AoBodyStyle, color = colors.primary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { showRelationDialog = false; duplicatePatient = null }) {
                        Text(generalL.cancel)
                    }
                }
            )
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
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, null, tint = if (checked) color else colors.textMuted, modifier = Modifier.size(20.dp))
            Text(text = label, color = if (checked) colors.text else colors.textMuted, style = AoBodyStyle)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = color,
                checkedTrackColor = color.copy(alpha = 0.3f),
                uncheckedThumbColor = colors.textMuted,
                uncheckedTrackColor = colors.surfaceAlt
            )
        )
    }
}
