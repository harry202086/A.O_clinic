package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.system.ClinicInfo
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageClinicsScreen(onBack: () -> Unit) {
    val L = LocalStrings.current
    val vm: ManageClinicsVm = hiltViewModel()
    
    val profile by vm.userProfile.collectAsState()
    val isOwner = profile?.role == UserRole.OWNER
    
    var showAddDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var inputField by remember { mutableStateOf("") }
    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopBar(
                title = if(isOwner) "Manage My Clinics" else "Workplaces",
                subtitle = "Switch between clinics",
                onBack = onBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            LargeFloatingActionButton(
                onClick = { if(isOwner) showAddDialog = true else showJoinDialog = true },
                containerColor = LocalAppColors.current.primary,
                contentColor = LocalAppColors.current.onPrimary,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.padding(bottom = 20.dp)
            ) {
                Icon(if(isOwner) Icons.Rounded.AddHomeWork else Icons.Rounded.AddLink, null, modifier = Modifier.size(30.dp))
            }
        }
    ) { pad ->
        GlassBackground {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(pad),
                contentPadding = PaddingValues(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                items(profile?.availableClinics ?: emptyList()) { clinic ->
                    val isActive = clinic.id == profile?.clinicId
                    ClinicBranchCard(clinic, isActive) { vm.selectClinic(clinic) }
                }
            }
        }
    }

    if (showAddDialog || showJoinDialog) {
        Dialog(onDismissRequest = { showAddDialog = false; showJoinDialog = false }) {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    AOClinicText(if(showAddDialog) "Add New Clinic" else "Join Existing Clinic", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Black)
                    
                    AOClinicTextField(
                        value = inputField,
                        onValueChange = { inputField = it },
                        label = if(showAddDialog) "Clinic Name" else "Enter Invite Code",
                        leadingIcon = { Icon(if(showAddDialog) Icons.Rounded.Storefront else Icons.Rounded.VpnKey, null, tint = LocalAppColors.current.primary) }
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AOClinicButton(
                            variant = ButtonVariant.GHOST,
                            onClick = { showAddDialog = false; showJoinDialog = false; inputField = "" },
                            text = L.cancel,
                            modifier = Modifier.weight(1f)
                        )
                        AOClinicButton(
                            onClick = { 
                                if(inputField.isNotBlank()) {
                                    if(showAddDialog) vm.addClinic(inputField) 
                                    else vm.joinClinic(inputField, {}, {})
                                    inputField = ""
                                    showAddDialog = false
                                    showJoinDialog = false
                                }
                            },
                            text = "Confirm",
                            modifier = Modifier.weight(1f),
                            enabled = inputField.isNotBlank()
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ClinicBranchCard(clinic: ClinicInfo, isActive: Boolean, onSwitch: () -> Unit) {
    AOClinicCard(
        onClick = if (!isActive) onSwitch else null,
        borderBrush = if (isActive) androidx.compose.ui.graphics.Brush.verticalGradient(listOf(PrimaryBlue, PrimaryBlue.copy(0.2f))) 
                      else androidx.compose.ui.graphics.Brush.verticalGradient(listOf(LocalAppColors.current.outline, Color.Transparent))
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Surface(
                color = if(isActive) LocalAppColors.current.primary else LocalAppColors.current.surfaceAlt,
                shape = CircleShape,
                modifier = Modifier.size(52.dp),
                border = if(!isActive) BorderStroke(1.dp, LocalAppColors.current.outline) else null
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.HomeWork, null, tint = if(isActive) LocalAppColors.current.onPrimary else LocalAppColors.current.textMuted, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                AOClinicText(clinic.name, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
                AOClinicText("Code: ${clinic.inviteCode}", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
            }
            if (isActive) {
                Surface(
                    color = LocalAppColors.current.success.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, LocalAppColors.current.success.copy(alpha = 0.2f))
                ) {
                    AOClinicText(
                        "ACTIVE", 
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp), 
                        color = LocalAppColors.current.success, 
                        style = MaterialTheme.typography.labelSmall, 
                        fontWeight = FontWeight.Black
                    )
                }
            } else {
                Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted)
            }
        }
    }
}
