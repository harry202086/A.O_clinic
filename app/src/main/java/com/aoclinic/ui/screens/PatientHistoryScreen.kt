package com.aoclinic.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.TopBar
import com.aoclinic.ui.screens.patient.PatientHistoryTabShared
import com.aoclinic.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientHistoryScreen(
    patientId: String,
    onBack: () -> Unit,
    onOpenProcedure: (visitId: String, toothNumber: Int, procedureType: String) -> Unit = { _, _, _ -> },
    onOpenLab: (patientId: String) -> Unit = {},
    onOpenFinance: (patientId: String) -> Unit = {},
    onOpenAppointment: () -> Unit = {},
    drawerState: DrawerState? = null,
    onMenu: () -> Unit = {}
) {
    val L = LocalStrings.current
    val vm: PatientProfileVm = hiltViewModel()
    val patient by vm.patient.collectAsState()
    val timeline by vm.patientTimeline.collectAsState(initial = emptyList())

    LaunchedEffect(patientId) { vm.init(patientId) }

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                TopBar(
                    title = L.visit_history,
                    subtitle = patient?.name ?: "Loading...",
                    onBack = onBack,
                    onMenu = onMenu
                )
            }
        ) { pad ->
            Box(Modifier.fillMaxSize().padding(pad)) {
                PatientHistoryTabShared(
                    timelineList = timeline,
                    onOpenProcedure = onOpenProcedure,
                    onOpenLab = onOpenLab,
                    onOpenFinance = onOpenFinance,
                    onOpenAppointment = onOpenAppointment
                )
            }
        }
    }
}
