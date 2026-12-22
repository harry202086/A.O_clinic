package com.aoclinic.ui.screens.patient

import android.app.DatePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.aoclinic.data.db.PatientAllergyEntity
import com.aoclinic.data.db.PatientConditionEntity
import com.aoclinic.data.db.PatientMedicationEntity
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.domain.isValidTransition

fun formatSeverity(sev: String, medHistL: MedicalHistoryStrings): String {
    return when (sev.uppercase()) {
        "SEVERE" -> medHistL.severity_severe
        "MODERATE" -> medHistL.severity_moderate
        "MILD" -> medHistL.severity_mild
        "UNKNOWN" -> medHistL.severity_unknown
        else -> sev
    }
}

fun formatStatus(status: String, medHistL: MedicalHistoryStrings): String {
    return when (status.uppercase()) {
        "ACTIVE" -> medHistL.status_active
        "ON_HOLD" -> medHistL.status_on_hold
        "STOPPED" -> medHistL.status_stopped
        "COMPLETED" -> medHistL.status_completed
        else -> status
    }
}

fun formatAllergyType(type: String, medHistL: MedicalHistoryStrings): String {
    return when (type.uppercase()) {
        "DRUG" -> medHistL.allergy_type_drug
        "FOOD" -> medHistL.allergy_type_food
        "ENVIRONMENTAL" -> medHistL.allergy_type_environmental
        "LATEX" -> medHistL.allergy_type_latex
        "OTHER" -> medHistL.allergy_type_other
        "UNKNOWN" -> medHistL.allergy_type_unknown
        else -> type
    }
}

@Composable
fun AddAllergyDialog(
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (allergen: String, type: String, severity: String, reaction: String, onsetDate: Long) -> Unit
) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var allergen by remember { mutableStateOf("") }
    var reaction by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf("UNKNOWN") }
    var type by remember { mutableStateOf("UNKNOWN") }
    var onsetDateStr by remember { mutableStateOf("") }
    var onsetDateError by remember { mutableStateOf<String?>(null) }

    val types = listOf("DRUG", "FOOD", "ENVIRONMENTAL", "LATEX", "OTHER", "UNKNOWN")
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")
    val sdf = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply {
            isLenient = false
        }
    }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        AOClinicCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AOClinicText("Add Allergy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = allergen, onValueChange = { allergen = it }, label = "Allergen Substance *", readOnly = isSubmitting)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AOClinicTextField(value = onsetDateStr, onValueChange = { onsetDateStr = it; onsetDateError = null }, label = medHistL.start_date, readOnly = isSubmitting)
                    onsetDateError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }
                AOClinicTextField(value = reaction, onValueChange = { reaction = it }, label = "Reaction Description", readOnly = isSubmitting)
                
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.allergy_type, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        types.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { if (!isSubmitting) type = t },
                                label = { Text(t, fontSize = 10.sp) },
                                enabled = !isSubmitting
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.severity, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { if (!isSubmitting) severity = s },
                                label = { Text(formatSeverity(s, medHistL), fontSize = 10.sp) },
                                enabled = !isSubmitting
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(
                        onClick = {
                            if (allergen.isNotBlank() && !isSubmitting) {
                                val parsedOnset = if (onsetDateStr.isBlank()) {
                                    onsetDateError = null
                                    0L
                                } else {
                                    try {
                                        onsetDateError = null
                                        sdf.parse(onsetDateStr.trim())?.time ?: 0L
                                    } catch (_: Exception) {
                                        onsetDateError = medHistL.invalid_date_format
                                        null
                                    }
                                }
                                if (parsedOnset != null) {
                                    onConfirm(allergen, type, severity, reaction, parsedOnset)
                                }
                            }
                        },
                        text = if (isSubmitting) medHistL.saving else "Add",
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                        enabled = !isSubmitting
                    )
                }
            }
        }
    }
}

@Composable
fun EditAllergyDialog(
    allergy: PatientAllergyEntity,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (allergen: String, type: String, severity: String, reaction: String, onsetDate: Long) -> Unit
) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var allergen by remember { mutableStateOf(allergy.allergen) }
    var reaction by remember { mutableStateOf(allergy.reactionDescription) }
    var severity by remember { mutableStateOf(allergy.severity) }
    var type by remember { mutableStateOf(allergy.allergyType) }
    var onsetDateStr by remember {
        mutableStateOf(if (allergy.onsetDate > 0L) SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(allergy.onsetDate)) else "")
    }
    var onsetDateError by remember { mutableStateOf<String?>(null) }

    val types = listOf("DRUG", "FOOD", "ENVIRONMENTAL", "LATEX", "OTHER", "UNKNOWN")
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")
    val sdf = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply {
            isLenient = false
        }
    }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        AOClinicCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AOClinicText(medHistL.edit_allergy, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = allergen, onValueChange = { allergen = it }, label = medHistL.allergen_substance, readOnly = isSubmitting)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AOClinicTextField(value = onsetDateStr, onValueChange = { onsetDateStr = it; onsetDateError = null }, label = medHistL.start_date, readOnly = isSubmitting)
                    onsetDateError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }
                AOClinicTextField(value = reaction, onValueChange = { reaction = it }, label = medHistL.reaction_description, readOnly = isSubmitting)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.allergy_type, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        types.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { if (!isSubmitting) type = t },
                                label = { Text(formatAllergyType(t, medHistL), fontSize = 10.sp) },
                                enabled = !isSubmitting
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.severity, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { if (!isSubmitting) severity = s },
                                label = { Text(formatSeverity(s, medHistL), fontSize = 10.sp) },
                                enabled = !isSubmitting
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(
                        onClick = {
                            if (allergen.isNotBlank() && !isSubmitting) {
                                val parsedOnset = if (onsetDateStr.isBlank()) {
                                    onsetDateError = null
                                    0L
                                } else {
                                    try {
                                        onsetDateError = null
                                        sdf.parse(onsetDateStr.trim())?.time ?: 0L
                                    } catch (_: Exception) {
                                        onsetDateError = medHistL.invalid_date_format
                                        null
                                    }
                                }
                                if (parsedOnset != null) {
                                    onConfirm(allergen, type, severity, reaction, parsedOnset)
                                }
                            }
                        },
                        text = if (isSubmitting) medHistL.saving else L.save,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                        enabled = !isSubmitting
                    )
                }
            }
        }
    }
}

@Composable
fun AddMedicationDialog(onDismiss: () -> Unit, onConfirm: (name: String, dose: String, frequency: String, indication: String) -> Unit) {
    val L = LocalStrings.current
    var name by remember { mutableStateOf("") }
    var dose by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("") }
    var indication by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Add Medication", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = name, onValueChange = { name = it }, label = "Medication Name *")
                AOClinicTextField(value = dose, onValueChange = { dose = it }, label = "Dose (e.g. 500mg)")
                AOClinicTextField(value = frequency, onValueChange = { frequency = it }, label = "Frequency (e.g. BID)")
                AOClinicTextField(value = indication, onValueChange = { indication = it }, label = "Indication")
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { if (name.isNotBlank()) onConfirm(name, dose, frequency, indication) }, text = "Add", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AddConditionDialog(isSubmitting: Boolean = false, onDismiss: () -> Unit, onConfirm: (name: String, severity: String, notes: String) -> Unit) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var name by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf("MODERATE") }
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Add Condition / Problem", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = name, onValueChange = { name = it }, label = "Condition Name *", readOnly = isSubmitting)
                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = "Clinical Notes", readOnly = isSubmitting)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.severity, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { if (!isSubmitting) severity = s },
                                label = { Text(formatSeverity(s, medHistL), fontSize = 10.sp) }
                            )
                        }
                    }
                }
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(onClick = { if (name.isNotBlank() && !isSubmitting) onConfirm(name, severity, notes) }, text = if (isSubmitting) medHistL.saving else "Add", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                }
            }
        }
    }
}

@Composable
fun EditConditionDialog(
    condition: PatientConditionEntity,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (name: String, severity: String, notes: String, onsetDate: Long) -> Unit
) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var name by remember { mutableStateOf(condition.conditionName) }
    var notes by remember { mutableStateOf(condition.notes) }
    var severity by remember { mutableStateOf(condition.severity) }
    var onsetDateStr by remember {
        mutableStateOf(if (condition.onsetDate > 0L) SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(condition.onsetDate)) else "")
    }
    var onsetDateError by remember { mutableStateOf<String?>(null) }
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")
    val sdf = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply {
            isLenient = false
        }
    }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        AOClinicCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AOClinicText(medHistL.edit_condition, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = name, onValueChange = { name = it }, label = medHistL.name_asterisk, readOnly = isSubmitting)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AOClinicTextField(value = onsetDateStr, onValueChange = { onsetDateStr = it; onsetDateError = null }, label = medHistL.onset_date, readOnly = isSubmitting)
                    onsetDateError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                }
                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = medHistL.clinical_notes, readOnly = isSubmitting)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.severity, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { if (!isSubmitting) severity = s },
                                label = { Text(formatSeverity(s, medHistL), fontSize = 10.sp) }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(
                        onClick = {
                            if (name.isNotBlank() && !isSubmitting) {
                                val parsedOnset = if (onsetDateStr.isBlank()) {
                                    onsetDateError = null
                                    0L
                                } else {
                                    try {
                                        onsetDateError = null
                                        sdf.parse(onsetDateStr.trim())?.time ?: 0L
                                    } catch (_: Exception) {
                                        onsetDateError = medHistL.invalid_date_format
                                        null
                                    }
                                }
                                if (parsedOnset != null) {
                                    onConfirm(name, severity, notes, parsedOnset)
                                }
                            }
                        },
                        text = if (isSubmitting) medHistL.saving else L.save,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                        enabled = !isSubmitting
                    )
                }
            }
        }
    }
}

@Composable
fun AddRiskDialog(onDismiss: () -> Unit, onConfirm: (name: String, severity: String, notes: String) -> Unit) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var name by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf("MODERATE") }
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AOClinicText(medHistL.add_patient_risk, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = name, onValueChange = { name = it }, label = medHistL.risk_name_asterisk)
                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = medHistL.risk_notes)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.severity, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { severity = s },
                                label = { Text(formatSeverity(s, medHistL), fontSize = 10.sp) }
                            )
                        }
                    }
                }
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { if (name.isNotBlank()) onConfirm(name, severity, notes) }, text = L.save, variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AddSurgeryDialog(onDismiss: () -> Unit, onConfirm: (procedureName: String, ageAtEvent: Int?, facility: String, notes: String) -> Unit) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var procedureName by remember { mutableStateOf("") }
    var ageStr by remember { mutableStateOf("") }
    var facility by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AOClinicText(medHistL.add_surgical_history, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = procedureName, onValueChange = { procedureName = it }, label = medHistL.procedure_name_asterisk)
                AOClinicTextField(value = ageStr, onValueChange = { if (it.isEmpty() || it.toIntOrNull() != null) ageStr = it }, label = medHistL.age_at_event, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                AOClinicTextField(value = facility, onValueChange = { facility = it }, label = medHistL.facility_name)
                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = medHistL.notes)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { 
                        if (procedureName.isNotBlank()) {
                            onConfirm(procedureName, ageStr.toIntOrNull(), facility, notes)
                        }
                    }, text = L.save, variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun EditMedicationDialog(
    medication: PatientMedicationEntity,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        dose: String,
        unit: String,
        route: String,
        frequency: String,
        indication: String,
        startDate: Long,
        stopDate: Long?,
        status: String,
        notes: String
    ) -> Unit
) {
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var name by remember { mutableStateOf(medication.medicationName) }
    var dose by remember { mutableStateOf(medication.dose) }
    var unit by remember { mutableStateOf(medication.unit) }
    var route by remember { mutableStateOf(medication.route) }
    var frequency by remember { mutableStateOf(medication.frequency) }
    var indication by remember { mutableStateOf(medication.indication) }
    var startDateStr by remember {
        mutableStateOf(if (medication.startDate > 0L) SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(medication.startDate)) else "")
    }
    var stopDateStr by remember {
        mutableStateOf(medication.stopDate?.let { if (it > 0L) SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(it)) else "" } ?: "")
    }
    var status by remember { mutableStateOf(medication.status) }
    var notes by remember { mutableStateOf(medication.notes) }

    var startDateError by remember { mutableStateOf<String?>(null) }
    var stopDateError by remember { mutableStateOf<String?>(null) }

    val statuses = listOf("ACTIVE", "ON_HOLD", "STOPPED", "COMPLETED")
    val sdf = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply {
            isLenient = false
        }
    }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        AOClinicCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AOClinicText(medHistL.edit_medication, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = name, onValueChange = { name = it }, label = medHistL.medication_name, readOnly = isSubmitting)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AOClinicTextField(value = dose, onValueChange = { dose = it }, label = medHistL.dose, readOnly = isSubmitting, modifier = Modifier.weight(1f))
                    AOClinicTextField(value = unit, onValueChange = { unit = it }, label = medHistL.unit, readOnly = isSubmitting, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    AOClinicTextField(value = route, onValueChange = { route = it }, label = medHistL.route, readOnly = isSubmitting, modifier = Modifier.weight(1f))
                    AOClinicTextField(value = frequency, onValueChange = { frequency = it }, label = medHistL.frequency, readOnly = isSubmitting, modifier = Modifier.weight(1f))
                }
                AOClinicTextField(value = indication, onValueChange = { indication = it }, label = medHistL.indication, readOnly = isSubmitting)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AOClinicTextField(value = startDateStr, onValueChange = { startDateStr = it; startDateError = null }, label = medHistL.start_date, readOnly = isSubmitting)
                        startDateError?.let { err ->
                            Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                        }
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        AOClinicTextField(value = stopDateStr, onValueChange = { stopDateStr = it; stopDateError = null }, label = medHistL.stop_date, readOnly = isSubmitting)
                        stopDateError?.let { err ->
                            Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(medHistL.status, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        statuses.forEach { s ->
                            val enabled = isValidTransition(status, s) && !isSubmitting
                            FilterChip(
                                selected = status == s,
                                onClick = { if (enabled) status = s },
                                label = { Text(formatStatus(s, medHistL), fontSize = 10.sp) },
                                enabled = enabled
                            )
                        }
                    }
                }

                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = medHistL.notes, readOnly = isSubmitting)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(
                        onClick = {
                            if (name.isNotBlank() && !isSubmitting) {
                                val parsedStart = if (startDateStr.isBlank()) {
                                    startDateError = null
                                    0L
                                } else {
                                    try {
                                        startDateError = null
                                        sdf.parse(startDateStr.trim())?.time ?: 0L
                                    } catch (_: Exception) {
                                        startDateError = medHistL.invalid_date_format
                                        null
                                    }
                                }

                                val parsedStop = if (stopDateStr.isBlank()) {
                                    stopDateError = null
                                    null
                                } else {
                                    try {
                                        stopDateError = null
                                        sdf.parse(stopDateStr.trim())?.time?.takeIf { it > 0L }
                                    } catch (_: Exception) {
                                        stopDateError = medHistL.invalid_date_format
                                        null
                                    }
                                }

                                if (parsedStart != null && parsedStop != null || (parsedStart != null && stopDateStr.isBlank())) {
                                    onConfirm(
                                        name,
                                        dose,
                                        unit,
                                        route,
                                        frequency,
                                        indication,
                                        parsedStart,
                                        parsedStop,
                                        status,
                                        notes
                                    )
                                }
                            }
                        },
                        text = if (isSubmitting) medHistL.saving else L.save,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                        enabled = !isSubmitting
                    )
                }
            }
        }
    }
}

internal fun localMidnightMillis(year: Int, month: Int, dayOfMonth: Int, timeZone: TimeZone = TimeZone.getDefault()): Long =
    Calendar.getInstance(timeZone).apply { set(year, month, dayOfMonth, 0, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

@Composable
fun EditPregnancyDialog(
    condition: PatientConditionEntity?,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (onsetDate: Long, lmpConfirmed: Boolean) -> Unit
) {
    val context = LocalContext.current
    val L = LocalStrings.current
    val medHistL = L.medicalHistoryGroup
    var onsetDateStr by remember {
        mutableStateOf(if (condition?.onsetDate ?: 0L > 0L) SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).format(Date(condition!!.onsetDate)) else "")
    }
    val originalText = remember { onsetDateStr }
    val originalMillis = remember { condition?.onsetDate ?: 0L }
    var lmpConfirmed by remember { mutableStateOf(condition?.dateSource == "LMP") }
    var onsetDateError by remember { mutableStateOf<String?>(null) }
    val sdf = remember {
        SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).apply {
            isLenient = false
        }
    }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        AOClinicCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                AOClinicText(medHistL.pregnancy, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AOClinicTextField(
                            value = onsetDateStr,
                            onValueChange = {},
                            modifier = Modifier.weight(1f),
                            label = medHistL.last_menstrual_period,
                            readOnly = true,
                            textColor = LocalAppColors.current.text,
                            labelColor = LocalAppColors.current.textMuted,
                            borderColor = LocalAppColors.current.outline
                        )
                        if (onsetDateStr.isNotBlank() && !isSubmitting) {
                            IconButton(
                                onClick = {
                                    onsetDateStr = ""
                                    lmpConfirmed = false
                                    onsetDateError = null
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = L.general.delete,
                                    tint = LocalAppColors.current.textMuted
                                )
                            }
                        }
                        IconButton(
                            enabled = !isSubmitting,
                            onClick = {
                                val parsedDate = try {
                                    if (onsetDateStr.isNotBlank()) sdf.parse(onsetDateStr.trim()) else null
                                } catch (_: Exception) { null }
                                val seedMillis = parsedDate?.time ?: if (originalMillis > 0L) originalMillis else System.currentTimeMillis()
                                val cal = Calendar.getInstance().apply { timeInMillis = seedMillis }
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        val pickedText = sdf.format(Date(localMidnightMillis(year, month, dayOfMonth)))
                                        if (pickedText == originalText) {
                                            onsetDateStr = originalText
                                        } else {
                                            onsetDateStr = pickedText
                                            lmpConfirmed = false
                                            onsetDateError = null
                                        }
                                    },
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH),
                                    cal.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarMonth,
                                contentDescription = medHistL.last_menstrual_period,
                                tint = LocalAppColors.current.primary
                            )
                        }
                    }
                    if ((condition?.onsetDate ?: 0L) > 0L && condition?.dateSource != "LMP") {
                        Text(text = medHistL.lmp_unverified, fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                    }
                    onsetDateError?.let { err ->
                        Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                    }
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = lmpConfirmed, onCheckedChange = { lmpConfirmed = it }, enabled = !isSubmitting && onsetDateStr.isNotBlank())
                        Text(text = medHistL.lmp_confirmed, fontSize = 12.sp, color = LocalAppColors.current.textMuted)
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = L.cancel, variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(
                        onClick = {
                            val effectiveMillis = if (onsetDateStr.trim() == originalText.trim()) {
                                onsetDateError = null
                                originalMillis
                            } else if (onsetDateStr.isBlank()) {
                                onsetDateError = null
                                0L
                            } else {
                                try {
                                    onsetDateError = null
                                    sdf.parse(onsetDateStr.trim())?.time ?: 0L
                                } catch (_: Exception) {
                                    onsetDateError = medHistL.invalid_date_format
                                    null
                                }
                            }
                            if (effectiveMillis != null && !isSubmitting) {
                                onConfirm(effectiveMillis, lmpConfirmed && effectiveMillis > 0L)
                            }
                        },
                        text = if (isSubmitting) medHistL.saving else L.save,
                        variant = ButtonVariant.PRIMARY,
                        modifier = Modifier.weight(1f),
                        enabled = !isSubmitting
                    )
                }
            }
        }
    }
}
