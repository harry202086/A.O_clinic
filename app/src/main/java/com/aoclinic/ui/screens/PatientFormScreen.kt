package com.aoclinic.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.model.v2.CHILD_MAX_AGE_YEARS
import com.aoclinic.domain.model.v2.PatientGender
import com.aoclinic.domain.model.v2.genderFromStored
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientFormScreen(
    mode: PatientFormMode,
    patientId: String? = null,
    initialPhone: String = "",
    initialAddress: String = "",
    onBack: () -> Unit,
    onSaveAndVisit: ((String) -> Unit)? = null,
    onOpenPatient: ((String) -> Unit)? = null
) {
    val vm: PatientsVm = hiltViewModel()
    val uiState by vm.formState.collectAsState()
    val scope = rememberCoroutineScope()

    val strings = LocalStrings.current
    val L = strings.patientGroup
    val generalL = strings.general
    val colors = LocalAppColors.current

    // Form States
    var name by remember { mutableStateOf("") }
    var age by remember { mutableStateOf("") }
    var ageMonthsStr by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf(initialPhone) }
    var phone2 by remember { mutableStateOf("") }
    var phoneOwner by remember { mutableStateOf("PATIENT") }
    var address by remember { mutableStateOf(initialAddress) }
    var notes by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(PatientGender.MALE) }

    // Retained values for edit mode
    var loadedMedicalHistory by remember { mutableStateOf("") }
    var loadedChronicMeds by remember { mutableStateOf("") }
    var loadedForbiddenDrugs by remember { mutableStateOf("") }
    var loadedFamilyId by remember { mutableStateOf<String?>(null) }
    var loadedFamilyRole by remember { mutableStateOf<String?>(null) }
    var loadedHasHeartDisease by remember { mutableStateOf(false) }
    var loadedHasDiabetes by remember { mutableStateOf(false) }
    var loadedHasAllergy by remember { mutableStateOf(false) }
    var loadedIsOnBloodThinners by remember { mutableStateOf(false) }
    var loadedHasHepatitis by remember { mutableStateOf(false) }
    var loadedHasPregnancy by remember { mutableStateOf(false) }

    // Validation Errors
    var nameError by remember { mutableStateOf<String?>(null) }
    var ageError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var addressError by remember { mutableStateOf<String?>(null) }

    // Auto Detection & Family Linking states
    var activePatients by remember { mutableStateOf<List<PatientEntity>>(emptyList()) }
    var addressSuggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var linkedPatient by remember { mutableStateOf<PatientEntity?>(null) }
    var linkedRole by remember { mutableStateOf<String?>(null) }
    var dismissedExactMatchId by remember { mutableStateOf<String?>(null) }
    var dismissedPhoneMatchId by remember { mutableStateOf<String?>(null) }
    var dismissedNameMatchId by remember { mutableStateOf<String?>(null) }

    // Dialogs
    var duplicatePatient by remember { mutableStateOf<PatientEntity?>(null) }
    var showRelationDialog by remember { mutableStateOf(false) }
    var pendingRelationTarget by remember { mutableStateOf<PatientEntity?>(null) }
    var showOwnerDropdown by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        activePatients = vm.getActivePatients()
    }

    LaunchedEffect(address) {
        if (address.trim().length >= 2) {
            addressSuggestions = vm.getAddressSuggestions(address)
        } else {
            addressSuggestions = emptyList()
        }
    }

    // Load Data for Edit Mode
    LaunchedEffect(patientId) {
        vm.loadPatient(patientId)
    }

    LaunchedEffect(uiState.initialPatient) {
        uiState.initialPatient?.let { p ->
            name = p.name
            age = p.age.toString()
            ageMonthsStr = p.ageMonths?.toString() ?: ""
            phone = p.phone
            phone2 = p.phone2 ?: ""
            phoneOwner = p.phoneOwner
            address = p.address
            notes = p.notes ?: ""
            gender = genderFromStored(p.gender)

            loadedMedicalHistory = p.medicalHistory
            loadedChronicMeds = p.chronicMeds
            loadedForbiddenDrugs = p.forbiddenDrugs
            loadedFamilyId = p.familyId
            loadedFamilyRole = p.familyRole
            loadedHasHeartDisease = p.hasHeartDisease
            loadedHasDiabetes = p.hasDiabetes
            loadedHasAllergy = p.hasAllergy
            loadedIsOnBloodThinners = p.isOnBloodThinners
            loadedHasHepatitis = p.hasHepatitis
            loadedHasPregnancy = p.hasPregnancy
        }
    }

    LaunchedEffect(uiState.saveSuccessPatientId) {
        uiState.saveSuccessPatientId?.let {
            vm.resetNavigation()
            vm.resetFormSuccess()
            onBack()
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

    val parsedAge = age.toIntOrNull() ?: 0
    val isChild = parsedAge <= CHILD_MAX_AGE_YEARS

    // Automatic Live Matching Logic
    val digits = phone.filter { it.isDigit() }
    val trimmedName = name.trim().lowercase()

    val exactMatch = remember(digits, trimmedName, activePatients, patientId, dismissedExactMatchId) {
        if (digits.length >= 8 && trimmedName.length >= 3) {
            activePatients.find { p ->
                p.id != patientId &&
                p.id != dismissedExactMatchId &&
                p.phone.filter { it.isDigit() } == digits &&
                p.name.trim().lowercase() == trimmedName
            }
        } else null
    }

    val samePhoneMatch = remember(digits, activePatients, patientId, exactMatch, dismissedPhoneMatchId) {
        if (exactMatch == null && digits.length >= 8) {
            activePatients.find { p ->
                p.id != patientId &&
                p.id != dismissedPhoneMatchId &&
                p.phone.filter { it.isDigit() } == digits
            }
        } else null
    }

    val sameNameMatch = remember(trimmedName, activePatients, patientId, exactMatch, dismissedNameMatchId) {
        if (exactMatch == null && trimmedName.length >= 3) {
            activePatients.find { p ->
                p.id != patientId &&
                p.id != dismissedNameMatchId &&
                p.name.trim().lowercase() == trimmedName
            }
        } else null
    }

    val validationResult = validatePatientForm(name, age, phone, address)

    val executeSave = {
        val finalFamilyId = linkedPatient?.familyId ?: loadedFamilyId
        val finalFamilyRole = linkedRole ?: loadedFamilyRole

        vm.savePatient(
            mode = mode,
            name = name,
            age = age,
            phone = phone,
            address = address,
            gender = gender.name,
            medicalHistory = loadedMedicalHistory,
            chronicMeds = loadedChronicMeds,
            forbiddenDrugs = loadedForbiddenDrugs,
            familyId = finalFamilyId,
            familyRole = finalFamilyRole,
            hasHeartDisease = loadedHasHeartDisease,
            hasDiabetes = loadedHasDiabetes,
            hasAllergy = loadedHasAllergy,
            isOnBloodThinners = loadedIsOnBloodThinners,
            hasHepatitis = loadedHasHepatitis,
            hasPregnancy = loadedHasPregnancy,
            phone2 = phone2,
            phoneOwner = phoneOwner,
            notes = notes,
            ageMonths = if (parsedAge < 4) ageMonthsStr.toIntOrNull() else null,
            startVisit = false
        )
    }

    val handleSaveClick = {
        nameError = validationResult.nameError
        ageError = validationResult.ageError
        phoneError = validationResult.phoneError
        addressError = validationResult.addressError

        if (validationResult.isValid) {
            scope.launch {
                val dup = if (mode == PatientFormMode.ADD && linkedPatient == null) vm.findDuplicatePhone(phone, patientId) else null
                if (dup != null) {
                    duplicatePatient = dup
                } else {
                    executeSave()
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
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. HERO PREVIEW CARD
                item {
                    AoCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            PatientAvatar(
                                gender = gender,
                                ageYears = parsedAge,
                                size = 72.dp
                            )
                            Column {
                                Text(
                                    text = name.ifBlank { L.patient },
                                    style = AoSectionStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = if (name.isBlank()) colors.textMuted else colors.text
                                )
                                val category = if (isChild) "Child" else "Adult"
                                val ageText = if (parsedAge < 4 && ageMonthsStr.isNotBlank()) "${parsedAge}y ${ageMonthsStr}m" else "${parsedAge}y"
                                val subtitle = "${if (gender == PatientGender.FEMALE) L.female else L.male} · $category · $ageText"
                                Text(
                                    text = subtitle,
                                    style = AoCaptionStyle,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }

                // EXACT DUP CARD (WINS OVER ALL OTHER CARDS)
                if (exactMatch != null) {
                    item {
                        Surface(
                            color = colors.surfaceAlt,
                            shape = AoTheme.shapes.card,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Do you mean this person?",
                                    style = AoBodyStyle,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.text
                                )
                                Text(
                                    text = "${exactMatch.name} · ${exactMatch.phone}",
                                    style = AoCaptionStyle,
                                    color = colors.textMuted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AoButton(
                                        text = "Yes, open file",
                                        onClick = { onOpenPatient?.invoke(exactMatch.id) ?: onBack() },
                                        style = AoButtonStyle.Primary
                                    )
                                    AoButton(
                                        text = "Another person",
                                        onClick = { dismissedExactMatchId = exactMatch.id },
                                        style = AoButtonStyle.Text
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. FULL NAME *
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AoTextField(
                            value = name,
                            onValueChange = { name = it; nameError = null },
                            label = "${L.full_name} *",
                            isError = nameError != null,
                            supportingText = nameError ?: if (name.isNotBlank() && name.trim().length < 3) "Short name warning" else null,
                            leadingIcon = { Icon(Icons.Rounded.Person, null, tint = colors.primary) }
                        )

                        if (exactMatch == null && sameNameMatch != null) {
                            Surface(
                                color = colors.surfaceAlt,
                                shape = AoTheme.shapes.card,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Similar name found: ${sameNameMatch.name}", style = AoCaptionStyle, color = colors.text)
                                    }
                                    Row {
                                        TextButton(onClick = { pendingRelationTarget = sameNameMatch; showRelationDialog = true }) {
                                            Text("Link as family", style = AoCaptionStyle, color = colors.primary)
                                        }
                                        IconButton(onClick = { dismissedNameMatchId = sameNameMatch.id }) {
                                            Icon(Icons.Rounded.Close, null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. GENDER *
                item {
                    Column {
                        Text(
                            text = "${L.gender} *",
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

                // 4. AGE *
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AoTextField(
                            value = age,
                            onValueChange = { age = it.filter { c -> c.isDigit() }; ageError = null },
                            label = "${L.age} *",
                            isError = ageError != null,
                            supportingText = ageError,
                            modifier = Modifier.weight(1f),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )

                        if (parsedAge < 4) {
                            AoTextField(
                                value = ageMonthsStr,
                                onValueChange = { ageMonthsStr = it.filter { c -> c.isDigit() } },
                                label = "Months",
                                modifier = Modifier.weight(1f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }
                    }
                }

                // 5. PHONE * & PHONE OWNER
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            AoTextField(
                                value = phone,
                                onValueChange = {
                                    phone = it
                                    phoneError = null
                                    if (linkedPatient != null && digits != linkedPatient!!.phone.filter { c -> c.isDigit() }) {
                                        linkedPatient = null
                                        linkedRole = null
                                    }
                                },
                                label = "${L.phone} *",
                                isError = phoneError != null,
                                supportingText = phoneError,
                                modifier = Modifier.weight(1.5f),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                leadingIcon = { Icon(Icons.Rounded.Phone, null, tint = colors.primary) }
                            )

                            Box(modifier = Modifier.weight(1f)) {
                                Column {
                                    Text(
                                        text = "Phone Owner",
                                        style = AoLabelStyle,
                                        color = colors.textMuted,
                                        modifier = Modifier.padding(bottom = 6.dp)
                                    )
                                    OutlinedButton(
                                        onClick = { showOwnerDropdown = true },
                                        shape = AoTheme.shapes.input,
                                        modifier = Modifier.fillMaxWidth().height(52.dp)
                                    ) {
                                        Text(phoneOwner, style = AoCaptionStyle, color = colors.text)
                                    }
                                    DropdownMenu(
                                        expanded = showOwnerDropdown,
                                        onDismissRequest = { showOwnerDropdown = false },
                                        containerColor = colors.surface,
                                        shape = AoTheme.shapes.card
                                    ) {
                                        listOf("PATIENT", "FATHER", "MOTHER", "SPOUSE", "OTHER").forEach { owner ->
                                            DropdownMenuItem(
                                                text = { Text(owner) },
                                                onClick = { phoneOwner = owner; showOwnerDropdown = false }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isChild) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Quick owner:", style = AoCaptionStyle, color = colors.textMuted)
                                FilterChip(
                                    selected = phoneOwner == "FATHER",
                                    onClick = { phoneOwner = "FATHER" },
                                    label = { Text("Father") }
                                )
                                FilterChip(
                                    selected = phoneOwner == "MOTHER",
                                    onClick = { phoneOwner = "MOTHER" },
                                    label = { Text("Mother") }
                                )
                            }
                        }

                        // LINKED PILL
                        if (linkedPatient != null) {
                            Surface(
                                color = colors.surfaceAlt,
                                shape = AoTheme.shapes.chip,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Linked to ${linkedPatient!!.name} (${linkedRole ?: "Family"})",
                                        style = AoCaptionStyle,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.primary
                                    )
                                    IconButton(
                                        onClick = { linkedPatient = null; linkedRole = null },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(Icons.Rounded.Close, null, tint = colors.danger, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        if (exactMatch == null && samePhoneMatch != null) {
                            Surface(
                                color = colors.surfaceAlt,
                                shape = AoTheme.shapes.card,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Phone matches: ${samePhoneMatch.name}", style = AoCaptionStyle, color = colors.text)
                                    }
                                    Row {
                                        TextButton(onClick = { onOpenPatient?.invoke(samePhoneMatch.id) ?: onBack() }) {
                                            Text("Open file", style = AoCaptionStyle, color = colors.primary)
                                        }
                                        TextButton(onClick = { pendingRelationTarget = samePhoneMatch; showRelationDialog = true }) {
                                            Text("Link family", style = AoCaptionStyle, color = colors.primary)
                                        }
                                        IconButton(onClick = { dismissedPhoneMatchId = samePhoneMatch.id }) {
                                            Icon(Icons.Rounded.Close, null, tint = colors.textMuted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 7. SECOND PHONE
                item {
                    AoTextField(
                        value = phone2,
                        onValueChange = { phone2 = it },
                        label = "Second Phone (Optional)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        leadingIcon = { Icon(Icons.Rounded.Phone, null, tint = colors.textMuted) }
                    )
                }

                // 8. ADDRESS *
                item {
                    Column {
                        AoTextField(
                            value = address,
                            onValueChange = { address = it; addressError = null },
                            label = "${L.address} *",
                            isError = addressError != null,
                            supportingText = addressError,
                            leadingIcon = { Icon(Icons.Rounded.LocationOn, null, tint = colors.primary) }
                        )

                        if (addressSuggestions.isNotEmpty()) {
                            Surface(
                                color = colors.surfaceAlt,
                                shape = AoTheme.shapes.card,
                                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(4.dp)) {
                                    addressSuggestions.forEach { sug ->
                                        Text(
                                            text = sug,
                                            style = AoCaptionStyle,
                                            color = colors.text,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { address = sug; addressSuggestions = emptyList() }
                                                .padding(8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // 9. ADMINISTRATIVE NOTES
                item {
                    AoTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = "Administrative Notes (Optional)",
                        singleLine = false
                    )
                }

                // 10. SAVE BUTTON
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
                            enabled = validationResult.isValid,
                            loading = uiState.isSaving,
                            onClick = { handleSaveClick() },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Duplicate Phone Dialog
        duplicatePatient?.let { dup ->
            AlertDialog(
                onDismissRequest = { duplicatePatient = null },
                containerColor = LocalAppColors.current.surface,
                title = { Text(L.duplicate_phone_title) },
                text = { Text("The phone is already registered to ${dup.name}.") },
                confirmButton = {
                    TextButton(onClick = {
                        val target = dup
                        duplicatePatient = null
                        pendingRelationTarget = target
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
        if (showRelationDialog && pendingRelationTarget != null) {
            val relations = listOf("Father", "Mother", "Brother", "Sister", "Husband", "Wife", "Other Relative")
            AlertDialog(
                onDismissRequest = { showRelationDialog = false; pendingRelationTarget = null },
                containerColor = LocalAppColors.current.surface,
                title = { Text(L.select_relation) },
                text = {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(relations) { rel ->
                            TextButton(
                                onClick = {
                                    val target = pendingRelationTarget
                                    linkedPatient = target
                                    linkedRole = rel
                                    if (target != null) {
                                        vm.selectRelative(target)
                                    }
                                    showRelationDialog = false
                                    pendingRelationTarget = null
                                    executeSave()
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
                    TextButton(onClick = { showRelationDialog = false; pendingRelationTarget = null }) {
                        Text(generalL.cancel)
                    }
                }
            )
        }
    }
}
