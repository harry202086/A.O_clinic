package com.aoclinic.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.components.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    drawerState: DrawerState? = null
) {
    val L = LocalStrings.current
    val context = LocalContext.current
    val vm: SettingsVm = hiltViewModel()
    val auth = vm.authManager
    val userProfile by auth.userProfile.collectAsState()
    val scope = rememberCoroutineScope()
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var showMoneyCheckDialog by remember { mutableStateOf(false) }
    var moneyCheckResults by remember { mutableStateOf<List<com.aoclinic.data.db.ReversalAnomalyProjection>?>(null) }

    val lockDuration by vm.lockDuration.collectAsState()
    val biometricEnabled by vm.biometricEnabled.collectAsState()

    var showPasswordDialog by remember { mutableStateOf(false) }
    var passwordInput by remember { mutableStateOf("") }
    var pendingExportUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let {
            pendingExportUri = it
            showPasswordDialog = true
        }
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            DetailTopBar(
                title = L.settings,
                onBack = onBack,
                onMenu = { scope.launch { drawerState?.open() } }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 2. USER PROFILE SECTION
            item {
                UserProfileCard(
                    name = userProfile?.name ?: "Doctor",
                    role = userProfile?.role?.name ?: "Owner",
                    clinicName = userProfile?.clinicName ?: "AO Clinic",
                    onEdit = { onNavigate(Routes.EDIT_PROFILE) }
                )
            }

            // 3. SETTINGS GROUPS
            item {
                SettingsGroup(title = "CLINIC") {
                    SettingsRow(icon = Icons.Rounded.People, label = "Manage Doctors", onClick = { onNavigate(Routes.MANAGE_DOCTORS) })
                    SettingsRow(icon = Icons.Rounded.Storefront, label = "Manage Clinics", onClick = { onNavigate(Routes.MANAGE_CLINICS) })
                    SettingsRow(icon = Icons.Rounded.ListAlt, label = "Price List", onClick = { onNavigate(Routes.PRICE_LIST) })
                }
            }

            item {
                SettingsGroup(title = "DATA") {
                    SettingsRow(icon = Icons.Rounded.CloudUpload, label = "Backup & Restore", onClick = { onNavigate(Routes.SETTINGS_BACKUP) })
                    SettingsRow(icon = Icons.Rounded.FileDownload, label = "Export Data", onClick = { 
                        exportLauncher.launch("AO_Clinic_Backup_${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}.aobk")
                    })
                    if (com.aoclinic.BuildConfig.DEBUG && (userProfile?.role == com.aoclinic.system.UserRole.OWNER)) {
                        SettingsRow(icon = Icons.Rounded.AccountBalance, label = "Money check (read-only)", onClick = {
                            scope.launch {
                                moneyCheckResults = vm.runMoneyCheck()
                                showMoneyCheckDialog = true
                            }
                        })
                    }
                }
            }

            item {
                SettingsGroup(title = "SECURITY") {
                    SettingsRow(icon = Icons.Rounded.Lock, label = "Change PIN", onClick = { onNavigate(Routes.SETTINGS_SECURITY) })
                    
                    // Auto-lock slider
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Auto-lock timer", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                        val durations = listOf(60000L, 300000L, 900000L) // 1m, 5m, 15m
                        val sliderValue = when {
                            lockDuration <= durations[0] -> 0f
                            lockDuration <= durations[1] -> 1f
                            else -> 2f
                        }
                        Slider(
                            value = sliderValue,
                            onValueChange = { vm.setLockDuration(durations[it.toInt()]) },
                            valueRange = 0f..2f,
                            steps = 1,
                            colors = SliderDefaults.colors(thumbColor = Cyan, activeTrackColor = Cyan, inactiveTrackColor = Edge)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            listOf("1m", "5m", "15m").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = TextTertiary) }
                        }
                    }

                    SettingsRow(
                        icon = Icons.Rounded.Fingerprint,
                        label = "Biometric Lock",
                        trailing = {
                            Switch(
                                checked = biometricEnabled, 
                                onCheckedChange = { vm.setBiometricEnabled(it) }, 
                                colors = SwitchDefaults.colors(checkedThumbColor = Cyan, checkedTrackColor = CyanDim)
                            )
                        }
                    )
                }
            }

            item {
                SettingsGroup(title = "PREFERENCES") {
                    SettingsRow(
                        icon = Icons.Rounded.Language,
                        label = "Language",
                        trailing = {
                            var isEn by remember { mutableStateOf(true) }
                            Surface(
                                onClick = { isEn = !isEn },
                                shape = RoundedCornerShape(8.dp),
                                color = Layer2,
                                border = androidx.compose.foundation.BorderStroke(1.dp, Edge)
                            ) {
                                Text(
                                    text = if (isEn) "EN" else "AR",
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Cyan,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Notifications,
                        label = "Notifications",
                        trailing = {
                            var checked by remember { mutableStateOf(true) }
                            Switch(checked = checked, onCheckedChange = { checked = it }, colors = SwitchDefaults.colors(checkedThumbColor = Cyan, checkedTrackColor = CyanDim))
                        }
                    )
                }
            }

            // 4. LOGOUT BUTTON
            item {
                AOClinicButton(
                    text = L.logout,
                    variant = ButtonVariant.DANGER,
                    icon = Icons.AutoMirrored.Rounded.Logout,
                    onClick = { showLogoutConfirm = true },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showLogoutConfirm) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirm = false },
            title = { Text("Logout?") },
            text = { Text("Are you sure you want to sign out from your account?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        auth.logout()
                        onNavigate(Routes.LOGIN)
                    }
                }) {
                    Text("Logout", color = Red)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMoneyCheckDialog) {
        val results = moneyCheckResults ?: emptyList()
        val totalReversalAmount = results.sumOf { kotlin.math.abs(it.reversalAmount) }
        val first10 = results.take(10)

        AlertDialog(
            onDismissRequest = { showMoneyCheckDialog = false },
            title = { Text("Money check (read-only)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Count of rows: ${results.size}", fontWeight = FontWeight.Bold, color = TextPrimary)
                    Text("Total over-reversed: $totalReversalAmount", fontWeight = FontWeight.Bold, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    if (first10.isEmpty()) {
                        Text("No over-reversed rows found.", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    } else {
                        Text("First 10 rows:", style = MaterialTheme.typography.labelMedium, color = Cyan)
                        first10.forEach { row ->
                            val pEnd = if (row.patientId.length >= 4) row.patientId.takeLast(4) else row.patientId
                            val rEnd = if (row.recordId.length >= 4) row.recordId.takeLast(4) else row.recordId
                            Text(
                                "...$pEnd | ...$rEnd | ${row.chargeAmount} | ${row.reversalAmount} | ${row.status}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoneyCheckDialog = false }) {
                    Text("Close", color = Cyan)
                }
            }
        )
    }

    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                showPasswordDialog = false
                passwordInput = ""
                pendingExportUri = null
            },
            title = { Text("Set Backup Password") },
            text = {
                Column {
                    Text(
                        "Choose a strong password. You will need it to restore this backup later. Do not lose it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Password") },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingExportUri?.let { vm.exportData(context, it, passwordInput) }
                        showPasswordDialog = false
                        passwordInput = ""
                        pendingExportUri = null
                    },
                    enabled = passwordInput.length >= 4
                ) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPasswordDialog = false
                    passwordInput = ""
                    pendingExportUri = null
                }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun UserProfileCard(name: String, role: String, clinicName: String, onEdit: () -> Unit) {
    AOClinicCard(containerColor = Layer1) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Cyan, Purple))),
                contentAlignment = Alignment.Center
            ) {
                Text(name.take(1).uppercase(), color = Color.Black, fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
            
            Spacer(Modifier.width(16.dp))
            
            Column(Modifier.weight(1f)) {
                Text(text = name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = TextPrimary)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = CyanDim, shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = role.uppercase(),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Cyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (clinicName != name && clinicName.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(text = clinicName, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }
            
            IconButton(
                onClick = onEdit,
                colors = IconButtonDefaults.iconButtonColors(containerColor = Layer2.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Rounded.Edit, null, tint = Cyan, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.5.sp),
            color = TextTertiary,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 12.dp)
        )
        AOClinicCard(containerColor = Layer1, padding = 0.dp) {
            Column {
                content()
            }
        }
    }
}

@Composable
fun SettingsRow(
    icon: ImageVector,
    label: String,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onClick != null) { onClick?.invoke() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Layer2)
                .border(1.dp, Edge, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = TextSecondary, modifier = Modifier.size(18.dp))
        }
        
        Spacer(Modifier.width(16.dp))
        
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, modifier = Modifier.weight(1f))
        
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(Icons.Rounded.ChevronRight, null, tint = TextTertiary)
        }
    }
}
