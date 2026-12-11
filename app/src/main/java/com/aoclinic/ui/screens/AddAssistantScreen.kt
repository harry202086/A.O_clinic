package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.FormScaffold
import com.aoclinic.ui.components.AOClinicCard
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddAssistantScreen(
    onBack: () -> Unit,
    vm: ManageDoctorsVm = hiltViewModel()
) {
    val L = LocalStrings.current
    val assistants by vm.assistants.collectAsState()
    val uiState by vm.uiState.collectAsState()

    var assistantEmail by remember { mutableStateOf("") }
    var showDeleteConfirm by remember { mutableStateOf<UserProfile?>(null) }

    FormScaffold(
        title = if (L.save == "حفظ") "إدارة الفريق" else "Manage Staff",
        subtitle = if (L.save == "حفظ") "إضافة وإدارة المساعدين" else "Add and manage assistants",
        onBack = onBack,
        hasUnsavedChanges = false
    ) {
        // Add assistant card
        AOClinicCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PersonAdd, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    if (L.save == "حفظ") "ربط مساعد جديد" else "Link New Assistant",
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.text
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (L.save == "حفظ") "أدخل الإيميل الخاص بالمساعد لربطه بالعيادة"
                else "Enter the assistant's email to link them to your clinic.",
                color = LocalAppColors.current.textMuted, fontSize = 12.sp
            )
            Spacer(Modifier.height(14.dp))

            AOClinicTextField(
                value = assistantEmail,
                onValueChange = { 
                    assistantEmail = it
                    if (uiState.statusMessage != null) vm.clearStatus()
                },
                label = if (L.save == "حفظ") "إيميل المساعد" else "Assistant Email",
                leadingIcon = { Icon(Icons.Rounded.Email, null, tint = LocalAppColors.current.primary) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
            )

            if (uiState.statusMessage != null) {
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(
                            if (uiState.isError) LocalAppColors.current.danger.copy(.08f) else LocalAppColors.current.success.copy(.08f),
                            RoundedCornerShape(10.dp)
                        )
                        .border(1.dp,
                            if (uiState.isError) LocalAppColors.current.danger.copy(.2f) else LocalAppColors.current.success.copy(.2f),
                            RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        if (uiState.isError) Icons.Rounded.Error else Icons.Rounded.CheckCircle,
                        null,
                        tint = if (uiState.isError) LocalAppColors.current.danger else LocalAppColors.current.success,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(uiState.statusMessage!!, color = LocalAppColors.current.text, fontSize = 12.sp)
                }
            }

            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    vm.linkStaff(assistantEmail, UserRole.ASSISTANT)
                    assistantEmail = ""
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary),
                shape = RoundedCornerShape(14.dp),
                enabled = assistantEmail.isNotBlank() && !uiState.isLoading
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = LocalAppColors.current.onPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Rounded.Link, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (L.save == "حفظ") "ربط المساعد" else "Link Assistant",
                        fontWeight = FontWeight.ExtraBold, fontSize = 14.sp
                    )
                }
            }
        }

        // Current assistants
        if (assistants.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Group, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    if (L.save == "حفظ") "المساعدون الحاليون" else "Current Assistants",
                    fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = LocalAppColors.current.text
                )
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .background(LocalAppColors.current.primary.copy(.15f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text("${assistants.size}", color = LocalAppColors.current.primary,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }

            assistants.forEach { assistant ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = LocalAppColors.current.surfaceAlt,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            Modifier.size(44.dp)
                                .background(LocalAppColors.current.primary.copy(.15f), RoundedCornerShape(13.dp))
                                .border(1.dp, LocalAppColors.current.primary.copy(.25f), RoundedCornerShape(13.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Person, null,
                                tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            Text(assistant.email, color = LocalAppColors.current.text,
                                fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Row(
                                Modifier.padding(top = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(6.dp).background(LocalAppColors.current.success, CircleShape))
                                Text("Assistant", color = LocalAppColors.current.textMuted, fontSize = 10.sp)
                            }
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = assistant },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, null,
                                tint = LocalAppColors.current.danger.copy(.7f),
                                modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(LocalAppColors.current.surfaceAlt, RoundedCornerShape(16.dp))
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.GroupOff, null,
                        tint = LocalAppColors.current.textMuted.copy(alpha = 0.4f), modifier = Modifier.size(32.dp))
                    Text(
                        if (L.save == "حفظ") "لا يوجد مساعدون حتى الآن" else "No assistants yet",
                        color = LocalAppColors.current.textMuted, fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(40.dp))
    }

    // Delete confirm sheet
    showDeleteConfirm?.let { assistant ->
        ModalBottomSheet(
            onDismissRequest = { showDeleteConfirm = null },
            containerColor = LocalAppColors.current.surface,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Column(
                Modifier.padding(24.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.size(56.dp)
                        .background(LocalAppColors.current.danger.copy(.12f), CircleShape)
                        .border(1.dp, LocalAppColors.current.danger.copy(.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PersonOff, null,
                        tint = LocalAppColors.current.danger, modifier = Modifier.size(24.dp))
                }
                Text(
                    if (L.save == "حفظ") "إزالة المساعد" else "Remove Assistant",
                    fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = LocalAppColors.current.text
                )
                Text(
                    "${assistant.email}\n${if (L.save == "حفظ") "هل تريد إزالة هذا المساعد من العيادة؟" else "Remove this assistant from your clinic?"}",
                    color = LocalAppColors.current.textMuted, fontSize = 12.sp, textAlign = TextAlign.Center
                )
                Button(
                    onClick = {
                        vm.unlinkStaff(assistant.uid)
                        showDeleteConfirm = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.danger, contentColor = LocalAppColors.current.background),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(if (L.save == "حفظ") "إزالة" else "Remove", fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(
                    onClick = { showDeleteConfirm = null },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalAppColors.current.textMuted),
                    border = BorderStroke(1.dp, LocalAppColors.current.outline),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(if (L.save == "حفظ") "إلغاء" else "Cancel", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
