package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ClinicOnboardingScreen(
    onLogout: () -> Unit
) {
    val vm: ClinicOnboardingVm = hiltViewModel()
    val uiState by vm.uiState.collectAsState()
    val L = LocalStrings.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LocalAppColors.current.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = L.setup_first_clinic,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = L.create_or_join_clinic,
                color = LocalAppColors.current.textMuted,
                fontSize = 14.sp
            )

            Spacer(Modifier.height(32.dp))

            when (uiState.step) {
                OnboardingStep.CREATE_CLINIC -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = L.create_new_clinic,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.primary,
                                fontSize = 16.sp
                            )
                            SmartTextField(
                                value = uiState.clinicName,
                                onValueChange = { vm.updateClinicName(it) },
                                label = L.clinic_name_label,
                                leadingIcon = { Icon(Icons.Rounded.Business, null, tint = LocalAppColors.current.primary) },
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (uiState.error != null) {
                                Text(
                                    text = uiState.error!!,
                                    color = LocalAppColors.current.danger,
                                    fontSize = 12.sp
                                )
                            }

                            AOClinicButton(
                                text = L.create_clinic_button,
                                variant = ButtonVariant.PRIMARY,
                                loading = uiState.isLoading,
                                onClick = { vm.createClinic() },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    OutlinedButton(
                        onClick = { vm.setStep(OnboardingStep.JOIN_INPUT) },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Text(L.join_existing_clinic, color = LocalAppColors.current.text)
                    }
                }

                OnboardingStep.JOIN_INPUT -> {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Text(
                                text = L.join_existing_clinic,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.warning,
                                fontSize = 16.sp
                            )
                            Text(
                                text = L.enter_invitation_code_hint,
                                color = LocalAppColors.current.textMuted,
                                fontSize = 13.sp
                            )

                            SmartTextField(
                                value = uiState.credentialInput,
                                onValueChange = { vm.updateCredentialInput(it) },
                                label = L.invitation_code_label,
                                leadingIcon = { Icon(Icons.Rounded.VpnKey, null, tint = LocalAppColors.current.warning) },
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (uiState.error != null) {
                                Text(
                                    text = uiState.error!!,
                                    color = LocalAppColors.current.danger,
                                    fontSize = 12.sp
                                )
                            }

                            AOClinicButton(
                                text = L.verify_invitation,
                                variant = ButtonVariant.PRIMARY,
                                loading = uiState.isLoading,
                                onClick = { vm.verifyCredential() },
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedButton(
                                onClick = { vm.setStep(OnboardingStep.CREATE_CLINIC) },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(L.back, color = LocalAppColors.current.text)
                            }
                        }
                    }
                }

                OnboardingStep.JOIN_PREVIEW -> {
                    val preview = uiState.previewData
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = LocalAppColors.current.surface),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.outline)
                    ) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.MarkEmailRead, null, tint = LocalAppColors.current.success)
                                Text(
                                    text = L.invitation_preview,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.success,
                                    fontSize = 18.sp
                                )
                            }

                            Surface(
                                color = LocalAppColors.current.surfaceAlt,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, LocalAppColors.current.outline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column {
                                        Text(L.clinic_name_label, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                        Text(preview?.clinicName ?: "-", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                    }

                                    Column {
                                        Text(L.invited_email, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                        Text(preview?.targetEmailNormalized ?: "-", style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.text)
                                    }

                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Column {
                                            Text(L.assigned_role, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                            Surface(color = LocalAppColors.current.primary.copy(alpha = 0.08f), shape = RoundedCornerShape(4.dp)) {
                                                Text(
                                                    text = preview?.role?.name ?: "-",
                                                    color = LocalAppColors.current.primary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Column {
                                            Text(L.status, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                            Text(preview?.status ?: "PENDING", color = LocalAppColors.current.success, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }

                                    if ((preview?.expiresAt ?: 0L) > 0) {
                                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                        Text(
                                            text = String.format(L.expires_format, sdf.format(Date(preview!!.expiresAt))),
                                            fontSize = 11.sp,
                                            color = LocalAppColors.current.textMuted
                                        )
                                    }
                                }
                            }

                            if (uiState.acceptError != null) {
                                Text(
                                    text = uiState.acceptError!!,
                                    color = LocalAppColors.current.danger,
                                    fontSize = 12.sp
                                )
                            }

                            AOClinicButton(
                                text = L.accept_invitation,
                                variant = ButtonVariant.PRIMARY,
                                loading = uiState.isAccepting,
                                enabled = !uiState.isAccepting,
                                onClick = { vm.acceptInvitation() },
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedButton(
                                onClick = { vm.setStep(OnboardingStep.JOIN_INPUT) },
                                enabled = !uiState.isAccepting,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(L.change_code_back, color = LocalAppColors.current.text)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            TextButton(onClick = onLogout) {
                Text(L.logout, color = LocalAppColors.current.danger)
            }
        }
    }
}
