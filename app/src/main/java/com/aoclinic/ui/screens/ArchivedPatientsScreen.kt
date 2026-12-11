package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.domain.AppResult
import com.aoclinic.system.AOFormatter
import com.aoclinic.ui.theme.v2.LocalAppColors
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ArchivedPatientsViewModel @Inject constructor(
    private val patientRepository: PatientRepository
) : ViewModel() {

    val archivedPatients: StateFlow<List<PatientEntity>> = patientRepository.getArchivedPatients()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    var isRestoring by mutableStateOf(false)
        private set

    fun restorePatient(patientId: String, onComplete: (Boolean) -> Unit) {
        viewModelScope.launch {
            isRestoring = true
            val result = patientRepository.restorePatient(patientId)
            isRestoring = false
            onComplete(result is AppResult.Success)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchivedPatientsScreen(
    onBack: () -> Unit,
    drawerState: DrawerState,
    vm: ArchivedPatientsViewModel = hiltViewModel()
) {
    val patients by vm.archivedPatients.collectAsStateWithLifecycle()
    var patientToRestore by remember { mutableStateOf<PatientEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Archived Patients", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (patients.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No archived patients",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(patients, key = { it.id }) { patient ->
                        ArchivedPatientCard(
                            patient = patient,
                            onRestoreClick = { patientToRestore = patient }
                        )
                    }
                }
            }

            patientToRestore?.let { patient ->
                AlertDialog(
                    onDismissRequest = { patientToRestore = null },
                    title = { Text("Restore Patient") },
                    text = { Text("Restore ${patient.name}? Their payments and visits will come back.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val target = patient
                                patientToRestore = null
                                vm.restorePatient(target.id) {}
                            },
                            enabled = !vm.isRestoring
                        ) {
                            Text("Restore")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { patientToRestore = null }) {
                            Text("Cancel")
                        }
                    },
                    containerColor = LocalAppColors.current.surface
                )
            }
        }
    }
}

@Composable
fun ArchivedPatientCard(
    patient: PatientEntity,
    onRestoreClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = patient.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                val archivedDate = patient.deletedAt?.let { AOFormatter.formatDateTime(it) } ?: "Unknown date"
                Text(
                    text = "Archived: $archivedDate",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onRestoreClick,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Restore,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore")
            }
        }
    }
}
