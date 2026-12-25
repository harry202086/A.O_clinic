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
import androidx.compose.ui.draw.alpha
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
import com.aoclinic.LocalAppLanguage
import com.aoclinic.LocalLanguageSetter
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.theme.v2.LocalThemeMode
import com.aoclinic.ui.theme.v2.LocalThemeModeSetter
import com.aoclinic.ui.theme.v2.ThemeMode
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.components.*
import com.aoclinic.ui.screens.profile.PasswordChangeForm
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
    drawerState: DrawerState? = null
) {
    val L = LocalStrings.current.settingsScreenGroup
    val generalL = LocalStrings.current.general
    val settingL = LocalStrings.current.settingGroup
    val procedureL = LocalStrings.current.procedureGroup
    val context = LocalContext.current
    val vm: SettingsVm = hiltViewModel()
    val auth = vm.authManager
    val userProfile by auth.userProfile.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val logoutHandler = rememberLogoutHandler {
        scope.launch {
            auth.logout()
            onNavigate(Routes.LOGIN)
        }
    }
    var showMoneyCheckDialog by remember { mutableStateOf(false) }
    var moneyCheckResults by remember { mutableStateOf<List<com.aoclinic.data.db.ReversalAnomalyProjection>?>(null) }

    val lockDuration by vm.lockDuration.collectAsState()
    val biometricEnabled by vm.biometricEnabled.collectAsState()
    val lockEnabled by vm.lockEnabled.collectAsState()
    val hasPasscode by vm.hasPasscode.collectAsState()

    var showPasswordDialog by remember { mutableStateOf(false) }
    var passwordInput by remember { mutableStateOf("") }
    var pendingExportUri by remember { mutableStateOf<android.net.Uri?>(null) }

    var showChangePasswordSheet by remember { mutableStateOf(false) }
    var changePasswordNew by remember { mutableStateOf("") }
    var changePasswordConfirm by remember { mutableStateOf("") }
    var changePasswordSaving by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let {
            pendingExportUri = it
            showPasswordDialog = true
        }
    }

    val visibleSections = remember(userProfile?.role) { visibleSettingsSections(userProfile?.role) }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            DetailTopBar(
                title = settingL.settings,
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
            if (SettingsSection.PROFILE in visibleSections) {
                item {
                    UserProfileCard(
                        name = userProfile?.name ?: "Doctor",
                        role = userProfile?.role?.name ?: "Owner",
                        clinicName = userProfile?.clinicName ?: "AO Clinic",
                        onEdit = { onNavigate(Routes.EDIT_PROFILE) }
                    )
                }
            }

            // 3. SETTINGS GROUPS
            if (SettingsSection.CLINIC in visibleSections) {
                item {
                    SettingsGroup(title = L.clinic_title) {
                        SettingsRow(icon = Icons.Rounded.People, label = L.manage_doctors, onClick = { onNavigate(Routes.MANAGE_DOCTORS) })
                        SettingsRow(icon = Icons.Rounded.Storefront, label = L.manage_clinics, onClick = { onNavigate(Routes.MANAGE_CLINICS) })
                        SettingsRow(icon = Icons.Rounded.ListAlt, label = L.price_list, onClick = { onNavigate(Routes.PRICE_LIST) })
                    }
                }
            }

            if (SettingsSection.DATA in visibleSections) {
                item {
                    SettingsGroup(title = L.data_title) {
                        SettingsRow(icon = Icons.Rounded.CloudUpload, label = L.backup_restore, onClick = { onNavigate(Routes.SETTINGS_BACKUP) })
                        SettingsRow(icon = Icons.Rounded.FileDownload, label = L.export_data, onClick = {
                            exportLauncher.launch("AO_Clinic_Backup_${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date())}.aobk")
                        })
                        val status by vm.status.collectAsState()
                        if (status != null) {
                            val isSuccess = status!!.contains("Successful") || status!!.contains("complete")
                            Text(
                                text = status!!,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 12.sp,
                                color = if (isSuccess) LocalAppColors.current.textMuted else LocalAppColors.current.danger,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                            )
                        }
                        if (com.aoclinic.BuildConfig.DEBUG && (userProfile?.role == com.aoclinic.system.UserRole.OWNER)) {
                            SettingsRow(icon = Icons.Rounded.AccountBalance, label = L.money_check, onClick = {
                                scope.launch {
                                    moneyCheckResults = vm.runMoneyCheck()
                                    showMoneyCheckDialog = true
                                }
                            })
                        }
                    }
                }
            }

            if (SettingsSection.CLINIC_PROFILE in visibleSections) {
                item {
                    SettingsGroup(title = settingL.clinic_profile_group) {
                        SettingsRow(
                            icon = Icons.Rounded.Business,
                            label = procedureL.settings_clinic_profile,
                            onClick = { onNavigate(Routes.SETTINGS_CLINIC) }
                        )
                    }
                }
            }

            if (SettingsSection.SECURITY in visibleSections) {
                item {
                    SettingsGroup(title = L.security_title) {
                        SettingsRow(icon = Icons.Rounded.LockReset, label = L.change_password, onClick = { showChangePasswordSheet = true })
                        SettingsRow(icon = Icons.Rounded.Lock, label = L.change_pin, onClick = { onNavigate(Routes.SETTINGS_SECURITY) })

                        SettingsRow(
                            icon = Icons.Rounded.LockOpen,
                            label = L.app_lock,
                            trailing = {
                                Switch(
                                    checked = lockEnabled,
                                    onCheckedChange = { vm.setLockEnabled(it) },
                                    enabled = hasPasscode,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = LocalAppColors.current.primary,
                                        checkedTrackColor = LocalAppColors.current.primary.copy(alpha = 0.15f)
                                    )
                                )
                            }
                        )

                        if (!lockEnabled) {
                            Text(
                                text = L.app_lock_required,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 12.sp,
                                color = LocalAppColors.current.textMuted,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                            )
                        }

                        // Auto-lock slider
                        Column(
                            modifier = Modifier
                                .padding(16.dp)
                                .alpha(if (lockEnabled) 1f else 0.4f)
                        ) {
                            Text(L.auto_lock_timer, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                            val durations = listOf(60000L, 300000L, 900000L) // 1m, 5m, 15m
                            val sliderValue = when {
                                lockDuration <= durations[0] -> 0f
                                lockDuration <= durations[1] -> 1f
                                else -> 2f
                            }
                            Slider(
                                value = sliderValue,
                                onValueChange = { if (lockEnabled) vm.setLockDuration(durations[it.toInt()]) },
                                valueRange = 0f..2f,
                                steps = 1,
                                enabled = lockEnabled,
                                colors = SliderDefaults.colors(
                                    thumbColor = LocalAppColors.current.primary,
                                    activeTrackColor = LocalAppColors.current.primary,
                                    inactiveTrackColor = LocalAppColors.current.outline
                                )
                            )
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                listOf("1m", "5m", "15m").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted) }
                            }
                        }

                        Box(modifier = Modifier.alpha(if (lockEnabled) 1f else 0.4f)) {
                            SettingsRow(
                                icon = Icons.Rounded.Fingerprint,
                                label = L.biometric_lock,
                                trailing = {
                                    Switch(
                                        checked = biometricEnabled,
                                        onCheckedChange = { if (lockEnabled) vm.setBiometricEnabled(it) },
                                        enabled = lockEnabled,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = LocalAppColors.current.primary,
                                            checkedTrackColor = LocalAppColors.current.primary.copy(alpha = 0.15f)
                                        )
                                    )
                                }
                            )
                        }
                    }
                }
            }

            if (SettingsSection.PREFERENCES in visibleSections) {
                item {
                    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(LocalAppLanguage.current, context.resources.configuration.locales[0].language)
                    val setLanguage = LocalLanguageSetter.current
                    SettingsGroup(title = L.preferences_title) {
                        SettingsRow(
                            icon = Icons.Rounded.BrightnessMedium,
                            label = L.theme_mode,
                            trailing = {
                                val themeMode = LocalThemeMode.current
                                val setThemeMode = LocalThemeModeSetter.current
                                var showMenu by remember { mutableStateOf(false) }
                                Box {
                                    Surface(
                                        onClick = { showMenu = true },
                                        shape = RoundedCornerShape(8.dp),
                                        color = LocalAppColors.current.surfaceAlt,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
                                    ) {
                                        Text(
                                            text = when (themeMode) {
                                                ThemeMode.DARK -> L.theme_dark
                                                ThemeMode.LIGHT -> L.theme_light
                                                ThemeMode.SYSTEM -> L.theme_system
                                            },
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = LocalAppColors.current.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text(L.theme_dark) },
                                            onClick = { setThemeMode(ThemeMode.DARK); showMenu = false }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(L.theme_light) },
                                            onClick = { setThemeMode(ThemeMode.LIGHT); showMenu = false }
                                        )
                                        DropdownMenuItem(
                                            text = { Text(L.theme_system) },
                                            onClick = { setThemeMode(ThemeMode.SYSTEM); showMenu = false }
                                        )
                                    }
                                }
                            }
                        )
                        SettingsRow(
                            icon = Icons.Rounded.Language,
                            label = L.language,
                            trailing = {
                                Surface(
                                    onClick = { setLanguage(if (isArabic) AppLanguage.EN else AppLanguage.AR) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = LocalAppColors.current.surfaceAlt,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline)
                                ) {
                                    Text(
                                        text = if (isArabic) "AR" else "EN",
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalAppColors.current.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // 4. LOGOUT BUTTON
            if (SettingsSection.LOGOUT in visibleSections) {
                item {
                    AOClinicButton(
                        text = settingL.logout,
                        variant = ButtonVariant.DANGER,
                        icon = Icons.AutoMirrored.Rounded.Logout,
                        onClick = { logoutHandler() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (showMoneyCheckDialog) {
        val results = moneyCheckResults ?: emptyList()
        val totalReversalAmount = results.sumOf { kotlin.math.abs(it.reversalAmount) }
        val first10 = results.take(10)

        AlertDialog(
            onDismissRequest = { showMoneyCheckDialog = false },
            containerColor = LocalAppColors.current.surface,
            title = { Text(L.money_check_title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(String.format(Locale.getDefault(), L.count_of_rows, results.size), fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                    Text(String.format(Locale.getDefault(), L.total_over_reversed, totalReversalAmount), fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                    Spacer(Modifier.height(8.dp))
                    if (first10.isEmpty()) {
                        Text(L.no_over_reversed_rows, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                    } else {
                        Text(L.first_10_rows, style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.primary)
                        first10.forEach { row ->
                            val pEnd = if (row.patientId.length >= 4) row.patientId.takeLast(4) else row.patientId
                            val rEnd = if (row.recordId.length >= 4) row.recordId.takeLast(4) else row.recordId
                            Text(
                                "...$pEnd | ...$rEnd | ${row.chargeAmount} | ${row.reversalAmount} | ${row.status}",
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.text
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoneyCheckDialog = false }) {
                    Text(L.close, color = LocalAppColors.current.primary)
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
            containerColor = LocalAppColors.current.surface,
            title = { Text(L.set_backup_password) },
            text = {
                Column {
                    Text(
                        L.backup_password_desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.textMuted
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(L.password_label) },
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
                ) { Text(L.confirm) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showPasswordDialog = false
                    passwordInput = ""
                    pendingExportUri = null
                }) { Text(L.cancel) }
            }
        )
    }

    if (showChangePasswordSheet) {
        ModalBottomSheet(
            onDismissRequest = {
                showChangePasswordSheet = false
                changePasswordNew = ""
                changePasswordConfirm = ""
            },
            containerColor = LocalAppColors.current.surface
        ) {
            PasswordChangeForm(
                newPassword = changePasswordNew,
                onNewPasswordChange = { changePasswordNew = it },
                confirmPassword = changePasswordConfirm,
                onConfirmPasswordChange = { changePasswordConfirm = it },
                isSaving = changePasswordSaving,
                onSubmit = {
                    if (changePasswordNew != changePasswordConfirm) {
                        scope.launch { snackbarHostState.showSnackbar(L.passwords_do_not_match) }
                        return@PasswordChangeForm
                    }
                    changePasswordSaving = true
                    scope.launch {
                        val success = vm.changePassword(changePasswordNew)
                        if (success) {
                            snackbarHostState.showSnackbar(L.password_changed_successfully)
                            changePasswordNew = ""
                            changePasswordConfirm = ""
                            showChangePasswordSheet = false
                        } else {
                            snackbarHostState.showSnackbar(L.password_change_failed)
                        }
                        changePasswordSaving = false
                    }
                }
            )
        }
    }
}

@Composable
fun UserProfileCard(name: String, role: String, clinicName: String, onEdit: () -> Unit) {
    AOClinicCard {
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
                    .background(Brush.linearGradient(listOf(Cyan, Purple))), // Exception preserved
                contentAlignment = Alignment.Center
            ) {
                Text(name.take(1).uppercase(), color = Color.Black, fontSize = 24.sp, fontWeight = FontWeight.Black) // Exception preserved
            }
            
            Spacer(Modifier.width(16.dp))
            
            Column(Modifier.weight(1f)) {
                Text(text = name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = LocalAppColors.current.text)
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = LocalAppColors.current.primary.copy(alpha = 0.15f), shape = RoundedCornerShape(4.dp)) {
                        Text(
                            text = role.uppercase(),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (clinicName != name && clinicName.isNotBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(text = clinicName, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                    }
                }
            }
            
            IconButton(
                onClick = onEdit,
                colors = IconButtonDefaults.iconButtonColors(containerColor = LocalAppColors.current.surfaceAlt.copy(alpha = 0.5f))
            ) {
                Icon(Icons.Rounded.Edit, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(18.dp))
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
            color = LocalAppColors.current.textMuted,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(start = 12.dp)
        )
        AOClinicCard(padding = 0.dp) {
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
                .background(LocalAppColors.current.surfaceAlt)
                .border(1.dp, LocalAppColors.current.outline, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, null, tint = LocalAppColors.current.textMuted, modifier = Modifier.size(18.dp))
        }
        
        Spacer(Modifier.width(16.dp))
        
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.text, modifier = Modifier.weight(1f))
        
        if (trailing != null) {
            trailing()
        } else if (onClick != null) {
            Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted)
        }
    }
}
