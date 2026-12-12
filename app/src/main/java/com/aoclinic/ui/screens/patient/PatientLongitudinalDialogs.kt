package com.aoclinic.ui.screens.patient

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.aoclinic.data.db.PatientAllergyEntity
import com.aoclinic.data.db.PatientConditionEntity
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun AddAllergyDialog(onDismiss: () -> Unit, onConfirm: (allergen: String, type: String, severity: String, reaction: String) -> Unit) {
    var allergen by remember { mutableStateOf("") }
    var reaction by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf("UNKNOWN") }
    var type by remember { mutableStateOf("UNKNOWN") }

    val types = listOf("DRUG", "FOOD", "ENVIRONMENTAL", "LATEX", "OTHER", "UNKNOWN")
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Add Allergy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = allergen, onValueChange = { allergen = it }, label = "Allergen Substance *")
                AOClinicTextField(value = reaction, onValueChange = { reaction = it }, label = "Reaction Description")
                
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Allergy Type", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        types.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Severity", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { severity = s },
                                label = { Text(s, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = "Cancel", variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { if (allergen.isNotBlank()) onConfirm(allergen, type, severity, reaction) }, text = "Add", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun EditAllergyDialog(
    allergy: PatientAllergyEntity,
    onDismiss: () -> Unit,
    onConfirm: (allergen: String, type: String, severity: String, reaction: String) -> Unit
) {
    var allergen by remember { mutableStateOf(allergy.allergen) }
    var reaction by remember { mutableStateOf(allergy.reactionDescription) }
    var severity by remember { mutableStateOf(allergy.severity) }
    var type by remember { mutableStateOf(allergy.allergyType) }

    val types = listOf("DRUG", "FOOD", "ENVIRONMENTAL", "LATEX", "OTHER", "UNKNOWN")
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Edit Allergy", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = allergen, onValueChange = { allergen = it }, label = "Allergen Substance *")
                AOClinicTextField(value = reaction, onValueChange = { reaction = it }, label = "Reaction Description")

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Allergy Type", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        types.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Severity", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { severity = s },
                                label = { Text(s, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = "Cancel", variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { if (allergen.isNotBlank()) onConfirm(allergen, type, severity, reaction) }, text = "Save", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AddMedicationDialog(onDismiss: () -> Unit, onConfirm: (name: String, dose: String, frequency: String, indication: String) -> Unit) {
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
                    AOClinicButton(onClick = onDismiss, text = "Cancel", variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { if (name.isNotBlank()) onConfirm(name, dose, frequency, indication) }, text = "Add", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AddConditionDialog(isSubmitting: Boolean = false, onDismiss: () -> Unit, onConfirm: (name: String, severity: String, notes: String) -> Unit) {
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
                    Text("Severity", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { if (!isSubmitting) severity = s },
                                label = { Text(s, fontSize = 10.sp) }
                            )
                        }
                    }
                }
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = "Cancel", variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(onClick = { if (name.isNotBlank() && !isSubmitting) onConfirm(name, severity, notes) }, text = if (isSubmitting) "Adding..." else "Add", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f), enabled = !isSubmitting)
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
    onConfirm: (name: String, severity: String, notes: String) -> Unit
) {
    var name by remember { mutableStateOf(condition.conditionName) }
    var notes by remember { mutableStateOf(condition.notes) }
    var severity by remember { mutableStateOf(condition.severity) }
    val severities = listOf("MILD", "MODERATE", "SEVERE", "UNKNOWN")

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Edit Condition", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = name, onValueChange = { name = it }, label = "Condition Name *", readOnly = isSubmitting)
                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = "Clinical Notes", readOnly = isSubmitting)

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Severity", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        severities.forEach { s ->
                            FilterChip(
                                selected = severity == s,
                                onClick = { if (!isSubmitting) severity = s },
                                label = { Text(s, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = "Cancel", variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                    AOClinicButton(onClick = { if (name.isNotBlank() && !isSubmitting) onConfirm(name, severity, notes) }, text = if (isSubmitting) "Saving..." else "Save", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f), enabled = !isSubmitting)
                }
            }
        }
    }
}

@Composable
fun AddRiskDialog(onDismiss: () -> Unit, onConfirm: (name: String, severity: String, notes: String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf("MODERATE") }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Add Patient Risk", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = name, onValueChange = { name = it }, label = "Risk Name *")
                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = "Risk Notes")
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = "Cancel", variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { if (name.isNotBlank()) onConfirm(name, severity, notes) }, text = "Add", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun AddSurgeryDialog(onDismiss: () -> Unit, onConfirm: (procedureName: String, ageAtEvent: Int?, facility: String, notes: String) -> Unit) {
    var procedureName by remember { mutableStateOf("") }
    var ageStr by remember { mutableStateOf("") }
    var facility by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicText("Add Surgical History", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                AOClinicTextField(value = procedureName, onValueChange = { procedureName = it }, label = "Procedure Name *")
                AOClinicTextField(value = ageStr, onValueChange = { if (it.isEmpty() || it.toIntOrNull() != null) ageStr = it }, label = "Age at Event (Years)", keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                AOClinicTextField(value = facility, onValueChange = { facility = it }, label = "Facility Name")
                AOClinicTextField(value = notes, onValueChange = { notes = it }, label = "Notes")
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AOClinicButton(onClick = onDismiss, text = "Cancel", variant = ButtonVariant.GHOST, modifier = Modifier.weight(1f))
                    AOClinicButton(onClick = { 
                        if (procedureName.isNotBlank()) {
                            onConfirm(procedureName, ageStr.toIntOrNull(), facility, notes)
                        }
                    }, text = "Add", variant = ButtonVariant.PRIMARY, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
