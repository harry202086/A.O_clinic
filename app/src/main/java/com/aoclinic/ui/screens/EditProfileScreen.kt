package com.aoclinic.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil.compose.AsyncImage
import com.aoclinic.system.UserRole
import com.aoclinic.system.UserProfile
import com.aoclinic.ui.components.TopBar
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(onBack: () -> Unit, vm: SettingsVm = hiltViewModel()) {
    val userProfile by vm.userProfile.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var name by remember { mutableStateOf("") }
    var clinicName by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    LaunchedEffect(userProfile) {
        userProfile?.let {
            name = it.name
            clinicName = it.clinicName
        }
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            TopBar(
                title = "Edit Profile",
                subtitle = userProfile?.email ?: "",
                onBack = onBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { pad ->
        Box(Modifier.fillMaxSize()) {
            // Optimized Background Glows
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(LocalAppColors.current.primary.copy(alpha = 0.04f), Color.Transparent),
                            center = Offset(1000f, 200f),
                            radius = 1200f
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.radialGradient(
                            colors = listOf(LocalAppColors.current.primary.copy(alpha = 0.04f), Color.Transparent),
                            center = Offset(0f, 1600f),
                            radius = 1200f
                        )
                    )
            )

            Column(
                modifier = Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Profile Image Selection
                Box(
                    modifier = Modifier
                        .size(120.dp)
                        .clip(CircleShape)
                        .background(LocalAppColors.current.surface)
                        .border(2.dp, LocalAppColors.current.primary.copy(0.3f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
                        uri?.let {
                            scope.launch {
                                val uid = userProfile?.uid ?: return@launch
                                val fileName = vm.saveProfileImage(it, uid)
                                if (fileName != null) {
                                    vm.updateProfile(name, if(userProfile?.role == UserRole.OWNER) clinicName else null, fileName)
                                    snackbarHostState.showSnackbar("Profile picture updated")
                                }
                            }
                        }
                    }

                    if (userProfile?.profileImage != null) {
                        AsyncImage(
                            model = vm.getProfileFile(userProfile!!.profileImage!!),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clickable { launcher.launch("image/*") }
                        )
                    } else {
                        IconButton(onClick = { launcher.launch("image/*") }) {
                            Icon(Icons.Rounded.AddAPhoto, null, tint = LocalAppColors.current.text.copy(0.6f), modifier = Modifier.size(40.dp))
                        }
                    }
                }

                Text("Tap to change profile picture", color = LocalAppColors.current.textMuted, fontSize = 12.sp)

                // Basic Info Section
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = LocalAppColors.current.surfaceAlt.copy(0.4f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Person, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("General Information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                        }

                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Display Name") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocalAppColors.current.text,
                                unfocusedTextColor = LocalAppColors.current.text,
                                focusedBorderColor = LocalAppColors.current.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedLabelColor = LocalAppColors.current.primary,
                                unfocusedLabelColor = LocalAppColors.current.textMuted
                            )
                        )

                        if (userProfile?.role == UserRole.OWNER) {
                            OutlinedTextField(
                                value = clinicName,
                                onValueChange = { clinicName = it },
                                label = { Text("Clinic Name") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LocalAppColors.current.text,
                                    unfocusedTextColor = LocalAppColors.current.text,
                                    focusedBorderColor = LocalAppColors.current.primary,
                                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                    focusedLabelColor = LocalAppColors.current.primary,
                                    unfocusedLabelColor = LocalAppColors.current.textMuted
                                )
                            )
                        }

                        Button(
                            onClick = {
                                isSaving = true
                                scope.launch {
                                    try {
                                        vm.updateProfile(name, if(userProfile?.role == UserRole.OWNER) clinicName else null)
                                        snackbarHostState.showSnackbar("Profile updated successfully")
                                    } catch (e: Exception) {
                                        snackbarHostState.showSnackbar("Update failed: ${e.message}")
                                    } finally {
                                        isSaving = false
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !isSaving && name.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary)
                        ) {
                            if (isSaving) CircularProgressIndicator(color = LocalAppColors.current.onPrimary, modifier = Modifier.size(24.dp))
                            else Text("Update Basic Info", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Security Section
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(28.dp),
                    color = LocalAppColors.current.surfaceAlt.copy(0.4f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lock, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                        }

                        OutlinedTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            label = { Text("New Password") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            visualTransformation = PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocalAppColors.current.text,
                                unfocusedTextColor = LocalAppColors.current.text,
                                focusedBorderColor = LocalAppColors.current.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedLabelColor = LocalAppColors.current.primary,
                                unfocusedLabelColor = LocalAppColors.current.textMuted
                            )
                        )

                        OutlinedTextField(
                            value = confirmPassword,
                            onValueChange = { confirmPassword = it },
                            label = { Text("Confirm New Password") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            visualTransformation = PasswordVisualTransformation(),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LocalAppColors.current.text,
                                unfocusedTextColor = LocalAppColors.current.text,
                                focusedBorderColor = LocalAppColors.current.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedLabelColor = LocalAppColors.current.primary,
                                unfocusedLabelColor = LocalAppColors.current.textMuted
                            )
                        )

                        Button(
                            onClick = {
                                if (newPassword != confirmPassword) {
                                    scope.launch { snackbarHostState.showSnackbar("Passwords do not match") }
                                    return@Button
                                }
                                isSaving = true
                                scope.launch {
                                    val success = vm.changePassword(newPassword)
                                    if (success) {
                                        snackbarHostState.showSnackbar("Password changed successfully")
                                        newPassword = ""
                                        confirmPassword = ""
                                    } else {
                                        snackbarHostState.showSnackbar("Failed to change password. Re-login might be required.")
                                    }
                                    isSaving = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !isSaving && newPassword.length >= 6,
                            colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary)
                        ) {
                            Text("Change Password", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                
                Spacer(Modifier.height(40.dp))
            }
        }
    }
}
