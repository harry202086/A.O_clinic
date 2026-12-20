package com.aoclinic.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.DetailTopBar
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors

@Composable
fun ClinicSettingsScreen(
    onBack: () -> Unit,
    vm: ClinicSettingsVm = hiltViewModel()
) {
    val strings = LocalStrings.current
    val uiState by vm.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    val savedMessage = strings.procedureGroup.clinic_profile_saved

    LaunchedEffect(uiState.showSuccessSnackbar) {
        if (uiState.showSuccessSnackbar) {
            snackbarHostState.showSnackbar(savedMessage)
            vm.dismissSnackbar()
        }
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = strings.procedureGroup.settings_clinic_profile,
                onBack = onBack
            )
        },
        bottomBar = {
            Surface(
                color = LocalAppColors.current.background,
                tonalElevation = 8.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Button(
                        onClick = { vm.saveSettings() },
                        enabled = uiState.isChanged && !uiState.isSaving,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary)
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = LocalAppColors.current.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = strings.procedureGroup.save_changes,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        if (uiState.isLoading) {
            Box(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (uiState.errorMessage != null) {
                    Surface(
                        color = LocalAppColors.current.surfaceAlt,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.errorMessage ?: "",
                            color = LocalAppColors.current.danger,
                            modifier = Modifier.padding(12.dp),
                            fontSize = 14.sp
                        )
                    }
                }

                // 1. Clinic name
                OutlinedTextField(
                    value = uiState.clinicName,
                    onValueChange = { vm.updateClinicName(it) },
                    label = { Text(strings.procedureGroup.clinic_name_label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // 2. Doctor name
                OutlinedTextField(
                    value = uiState.doctorName,
                    onValueChange = { vm.updateDoctorName(it) },
                    label = { Text(strings.procedureGroup.doctor_name_label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // 3. Specialty
                OutlinedTextField(
                    value = uiState.specialtyTitle,
                    onValueChange = { vm.updateSpecialtyTitle(it) },
                    label = { Text(strings.procedureGroup.specialty_label) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // 4. Phone
                OutlinedTextField(
                    value = uiState.phone,
                    onValueChange = { vm.updatePhone(it) },
                    label = { Text(strings.procedureGroup.phone_label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // 5. Address
                OutlinedTextField(
                    value = uiState.address,
                    onValueChange = { vm.updateAddress(it) },
                    label = { Text(strings.procedureGroup.address_label) },
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )

                // 6. Email
                OutlinedTextField(
                    value = uiState.email,
                    onValueChange = { vm.updateEmail(it) },
                    label = { Text(strings.procedureGroup.email_label) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }
        }
    }
}
