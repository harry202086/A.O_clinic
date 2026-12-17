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
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)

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
                text = if (isArabic) "إعداد عيادتك الأولى" else "Setup Your First Clinic",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (isArabic) "أنشئ عيادتك الجديدة أو انضم لعيادة قائمة" else "Create your new clinic or join an existing clinic",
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
                                text = if (isArabic) "إنشاء عيادة جديدة" else "Create New Clinic",
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.primary,
                                fontSize = 16.sp
                            )
                            SmartTextField(
                                value = uiState.clinicName,
                                onValueChange = { vm.updateClinicName(it) },
                                label = if (isArabic) "اسم العيادة" else "Clinic Name",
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
                                text = if (isArabic) "إنشاء العيادة" else "Create Clinic",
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
                        Text(if (isArabic) "الانضمام إلى عيادة موجودة" else "Join Existing Clinic", color = LocalAppColors.current.text)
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
                                text = if (isArabic) "الانضمام إلى عيادة موجودة" else "Join Existing Clinic",
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.warning,
                                fontSize = 16.sp
                            )
                            Text(
                                text = if (isArabic) "أدخل رمز الدعوة الخاص بك للانضمام للعيادة" else "Enter your invitation credential code (clinicId:invitationId)",
                                color = LocalAppColors.current.textMuted,
                                fontSize = 13.sp
                            )

                            SmartTextField(
                                value = uiState.credentialInput,
                                onValueChange = { vm.updateCredentialInput(it) },
                                label = if (isArabic) "رمز الدعوة" else "Invitation Credential Code",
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
                                text = if (isArabic) "التحقق من الدعوة" else "Verify Invitation",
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
                                Text(if (isArabic) "الرجوع" else "Back", color = LocalAppColors.current.text)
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
                                    text = if (isArabic) "تفاصيل الدعوة" else "Invitation Preview",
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
                                        Text(if (isArabic) "العيادة" else "Clinic Name", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                        Text(preview?.clinicName ?: "-", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                    }

                                    Column {
                                        Text(if (isArabic) "البريد المستهدف" else "Invited Email", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                        Text(preview?.targetEmailNormalized ?: "-", style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.text)
                                    }

                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Column {
                                            Text(if (isArabic) "الدور المخصص" else "Assigned Role", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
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
                                            Text(if (isArabic) "الحالة" else "Status", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                            Text(preview?.status ?: "PENDING", color = LocalAppColors.current.success, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }

                                    if ((preview?.expiresAt ?: 0L) > 0) {
                                        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
                                        Text(
                                            text = "${if (isArabic) "تاريخ الانتهاء:" else "Expires:"} ${sdf.format(Date(preview!!.expiresAt))}",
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
                                text = if (isArabic) "قبول الدعوة" else "Accept Invitation",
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
                                Text(if (isArabic) "تعديل الرمز" else "Change Code / Back", color = LocalAppColors.current.text)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            TextButton(onClick = onLogout) {
                Text(if (isArabic) "تسجيل الخروج" else "Sign Out", color = LocalAppColors.current.danger)
            }
        }
    }
}
