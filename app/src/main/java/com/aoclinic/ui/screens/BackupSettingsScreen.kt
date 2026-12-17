package com.aoclinic.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.documentfile.provider.DocumentFile
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import com.aoclinic.system.UserRole
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun BackupSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val vm: SettingsVm = hiltViewModel()
    val status by vm.status.collectAsState()
    val L = LocalStrings.current
    val backupL = L.backupGroup

    var passwordDialogMode by remember { mutableStateOf<String?>(null) } // "export", "restore"
    var passwordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var pendingUri by remember { mutableStateOf<Uri?>(null) }

    var showSetupBackupDialog by remember { mutableStateOf(false) }
    var setupPassword by remember { mutableStateOf("") }
    var setupConfirmPassword by remember { mutableStateOf("") }
    var setupSavedCheckbox by remember { mutableStateOf(false) }

    var showDeleteLegacyConfirmDialog by remember { mutableStateOf(false) }
    var deleteConfirmInput by remember { mutableStateOf("") }

    var selectedBackupItemForRestore by remember { mutableStateOf<BackupV2FileInfo?>(null) }
    var showRestoreBackupConfirmDialog by remember { mutableStateOf(false) }
    var restoreConfirmInput by remember { mutableStateOf("") }

    var selectedBackupItemForDelete by remember { mutableStateOf<BackupV2FileInfo?>(null) }
    var showDeleteBackupConfirmDialog by remember { mutableStateOf(false) }
    var deleteBackupConfirmInput by remember { mutableStateOf("") }

    var refreshTrigger by remember { mutableIntStateOf(0) }

    val treePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let {
            vm.setBackupTreeUri(context, it)
            if (vm.hasBackupPassword()) {
                vm.setAutoBackupV2Enabled(context, true)
            }
            refreshTrigger++
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        uri?.let {
            pendingUri = it
            passwordDialogMode = "export"
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        uri?.let {
            pendingUri = it
            passwordDialogMode = "restore"
        }
    }

    fun restartApp() {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
        if (launchIntent != null) {
            val restartIntent = Intent.makeRestartActivityTask(launchIntent.component)
            context.startActivity(restartIntent)
            Runtime.getRuntime().exit(0)
        }
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(title = "Backup & Restore", onBack = onBack)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Status Indicator if any
            if (status != null) {
                item {
                    Surface(
                        color = LocalAppColors.current.primary.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(16.dp), color = LocalAppColors.current.primary, strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                            Text(status!!, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.primary, modifier = Modifier.weight(1f))
                            IconButton(onClick = { vm.clearStatus() }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.Close, null, tint = LocalAppColors.current.primary)
                            }
                        }
                    }
                }
            }

            val vaultMigrationError = vm.getLastVaultMigrationError()
            if (!vaultMigrationError.isNullOrBlank()) {
                item {
                    Surface(
                        color = LocalAppColors.current.danger.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.danger),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                text = backupL.vault_migration_error,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.danger
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = vaultMigrationError,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.text
                            )
                        }
                    }
                }
            }

            // 1. BACKUP V2 CARD
            if (vm.authManager.hasAccess(UserRole.OWNER)) {
                item {
                    val hasPassword = vm.hasBackupPassword()
                    val treeUriStr = vm.getBackupTreeUri()
                    val folderName = if (treeUriStr != null) {
                        val treeUri = Uri.parse(treeUriStr)
                        DocumentFile.fromTreeUri(context, treeUri)?.name ?: treeUri.lastPathSegment ?: treeUriStr
                    } else null

                    val lastTime by vm.lastBackupTime.collectAsState()
                    val lastSize by vm.lastBackupSize.collectAsState()

                    val lastBackupText = if (lastTime == 0L) {
                        backupL.no_backup_yet
                    } else {
                        val formattedDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH).format(Date(lastTime))
                        val sizeMb = "%.2f".format(lastSize / 1024.0 / 1024.0)
                        String.format(Locale.getDefault(), backupL.backup_success_format, formattedDate, sizeMb)
                    }

                    val backupFiles = remember(treeUriStr, refreshTrigger, status) {
                        if (treeUriStr != null) vm.listBackupV2Files(context) else emptyList()
                    }

                    AOClinicCard {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = backupL.backup_recovery_v2,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = LocalAppColors.current.warning
                                    )
                                    if (folderName != null) {
                                        Text(
                                            text = String.format(Locale.getDefault(), backupL.backup_folder_format, folderName),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = LocalAppColors.current.textMuted
                                        )
                                    }
                                }

                                if (hasPassword && folderName != null) {
                                    TextButton(onClick = { treePickerLauncher.launch(null) }) {
                                        Text(backupL.change_folder, color = LocalAppColors.current.primary, fontSize = 12.sp)
                                    }
                                }
                            }

                            Text(
                                text = lastBackupText,
                                style = MaterialTheme.typography.bodySmall,
                                color = LocalAppColors.current.textMuted
                            )

                            if (!hasPassword || folderName == null) {
                                AOClinicButton(
                                    text = backupL.setup_backup,
                                    variant = ButtonVariant.PRIMARY,
                                    onClick = {
                                        setupPassword = ""
                                        setupConfirmPassword = ""
                                        setupSavedCheckbox = false
                                        showSetupBackupDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                AOClinicButton(
                                    text = backupL.backup_now,
                                    variant = ButtonVariant.PRIMARY,
                                    onClick = {
                                        vm.exportBackupV2Now(context)
                                        refreshTrigger++
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (backupFiles.isNotEmpty()) {
                                    HorizontalDivider(color = LocalAppColors.current.outline)
                                    Text(
                                        text = backupL.saved_backups,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LocalAppColors.current.textMuted,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        backupFiles.forEach { item ->
                                            val formattedDate = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH).format(Date(item.lastModified))
                                            val sizeMb = "%.2f".format(item.fileSize / 1024.0 / 1024.0)

                                            Surface(
                                                color = LocalAppColors.current.surfaceAlt,
                                                shape = RoundedCornerShape(10.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(item.fileName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                                        Text("${sizeMb} MB", style = MonoStyle.copy(fontSize = 11.sp, color = LocalAppColors.current.textMuted))
                                                    }

                                                    if (item.isValid && item.manifest != null) {
                                                        val patientsCount = item.manifest.tableCounts["patients"] ?: 0L
                                                        Text(
                                                            text = String.format(Locale.getDefault(), backupL.backup_item_info_format, formattedDate, patientsCount, item.manifest.mediaFileCount),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = LocalAppColors.current.textMuted
                                                        )

                                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                            TextButton(onClick = {
                                                                selectedBackupItemForRestore = item
                                                                restoreConfirmInput = ""
                                                                showRestoreBackupConfirmDialog = true
                                                            }) {
                                                                Text(backupL.restore_now, color = LocalAppColors.current.primary, fontSize = 12.sp)
                                                            }

                                                            TextButton(onClick = {
                                                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                                    type = "application/zip"
                                                                    putExtra(Intent.EXTRA_STREAM, item.fileUri)
                                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                                }
                                                                context.startActivity(Intent.createChooser(shareIntent, "Share Backup"))
                                                            }) {
                                                                Text(L.general.view_all, color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                                            }

                                                            TextButton(onClick = {
                                                                selectedBackupItemForDelete = item
                                                                deleteBackupConfirmInput = ""
                                                                showDeleteBackupConfirmDialog = true
                                                            }) {
                                                                Text(L.general.delete, color = LocalAppColors.current.danger, fontSize = 12.sp)
                                                            }
                                                        }
                                                    } else {
                                                        Text(backupL.invalid_corrupt, color = LocalAppColors.current.danger, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                        TextButton(onClick = {
                                                            selectedBackupItemForDelete = item
                                                            deleteBackupConfirmInput = ""
                                                            showDeleteBackupConfirmDialog = true
                                                        }) {
                                                            Text(L.general.delete, color = LocalAppColors.current.danger, fontSize = 12.sp)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. DAILY AUTO-BACKUP CARD
            item {
                AutoBackupCard(vm) {
                    setupPassword = ""
                    setupConfirmPassword = ""
                    setupSavedCheckbox = false
                    showSetupBackupDialog = true
                }
            }

            // 3. ADVANCED SECTION
            item {
                var isAdvancedExpanded by remember { mutableStateOf(false) }
                val report = vm.getLastMigrationReport()

                AOClinicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isAdvancedExpanded = !isAdvancedExpanded },
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = backupL.advanced,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = LocalAppColors.current.warning
                            )
                            Icon(
                                imageVector = if (isAdvancedExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = LocalAppColors.current.textMuted
                            )
                        }

                        AnimatedVisibility(visible = isAdvancedExpanded) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                HorizontalDivider(color = LocalAppColors.current.outline)

                                AOClinicButton(
                                    text = backupL.restore_legacy_v1,
                                    variant = ButtonVariant.GHOST,
                                    onClick = { restoreLauncher.launch("*/*") },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                AOClinicButton(
                                    text = backupL.export_json,
                                    variant = ButtonVariant.GHOST,
                                    onClick = {
                                        exportLauncher.launch("AO_Clinic_Export_${SimpleDateFormat("yyyyMMdd", Locale.ENGLISH).format(Date())}.json")
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (com.aoclinic.BuildConfig.DEBUG || vm.authManager.hasAccess(UserRole.OWNER)) {
                                    Surface(
                                        color = LocalAppColors.current.surfaceAlt,
                                        shape = RoundedCornerShape(12.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.outline),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Text(
                                                text = backupL.legacy_media_migration,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = LocalAppColors.current.warning
                                            )
                                            if (report != null) {
                                                Text(
                                                    text = "Files: ${report.totalFiles} (${"%.2f".format(report.totalBytes / 1024.0 / 1024.0)}MB) | Copied: ${report.copied} | Skipped: ${report.skipped} | Failed: ${report.failed.size} | Verified: ${report.allVerified}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = LocalAppColors.current.textMuted
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                AOClinicButton(
                                                    text = backupL.migrate_legacy_media,
                                                    variant = ButtonVariant.PRIMARY,
                                                    onClick = { vm.migrateLegacyMedia() },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                val showDeleteButton = com.aoclinic.BuildConfig.DEBUG || (report?.allVerified == true)
                                                if (showDeleteButton) {
                                                    AOClinicButton(
                                                        text = backupL.delete_legacy_copies,
                                                        variant = ButtonVariant.DANGER,
                                                        onClick = {
                                                            deleteConfirmInput = ""
                                                            showDeleteLegacyConfirmDialog = true
                                                        },
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. DEVELOPER TOOLS
            if (com.aoclinic.BuildConfig.DEBUG) {
                item {
                    var isDebugExpanded by remember { mutableStateOf(false) }

                    AOClinicCard {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { isDebugExpanded = !isDebugExpanded },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = backupL.developer_tools,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = LocalAppColors.current.primary
                                )
                                Icon(
                                    imageVector = if (isDebugExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = LocalAppColors.current.textMuted
                                )
                            }

                            AnimatedVisibility(visible = isDebugExpanded) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    HorizontalDivider(color = LocalAppColors.current.outline)

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        AOClinicButton(
                                            text = backupL.run_auto_backup_now,
                                            variant = ButtonVariant.PRIMARY,
                                            onClick = { com.aoclinic.system.BackupAutoWorker.runNow(context) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        AOClinicButton(
                                            text = backupL.simulate_stale,
                                            variant = ButtonVariant.GHOST,
                                            onClick = { vm.simulateStaleBackup() },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    AOClinicButton(
                                        text = backupL.simulate_retention,
                                        variant = ButtonVariant.GHOST,
                                        onClick = { vm.simulateRetention() },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. STATUS LOG
            item {
                StatusLogSection(status)
            }
        }
    }

    if (showSetupBackupDialog) {
        val isSetupValid = setupPassword.length >= 8 && setupPassword == setupConfirmPassword && setupSavedCheckbox
        AlertDialog(
            onDismissRequest = { showSetupBackupDialog = false },
            containerColor = LocalAppColors.current.surface,
            title = { Text(backupL.setup_backup_password) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = backupL.setup_password_desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.warning
                    )

                    OutlinedTextField(
                        value = setupPassword,
                        onValueChange = { setupPassword = it },
                        label = { Text(backupL.backup_password_hint) },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = setupConfirmPassword,
                        onValueChange = { setupConfirmPassword = it },
                        label = { Text(L.authGroup.confirm_password) },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = setupSavedCheckbox,
                            onCheckedChange = { setupSavedCheckbox = it },
                            colors = CheckboxDefaults.colors(checkedColor = LocalAppColors.current.primary)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(backupL.saved_in_safe_place, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.text)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSetupBackupDialog = false
                        vm.addBackupPassword(context, setupPassword.toCharArray())
                        treePickerLauncher.launch(null)
                    },
                    enabled = isSetupValid
                ) { Text(backupL.proceed_select_folder) }
            },
            dismissButton = {
                TextButton(onClick = { showSetupBackupDialog = false }) { Text(L.general.cancel) }
            }
        )
    }

    if (showRestoreBackupConfirmDialog && selectedBackupItemForRestore != null) {
        val isRestoreConfirmValid = restoreConfirmInput.trim().equals("استرجاع", ignoreCase = true) ||
                                     restoreConfirmInput.trim().equals("RESTORE", ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                showRestoreBackupConfirmDialog = false
                selectedBackupItemForRestore = null
                restoreConfirmInput = ""
            },
            containerColor = LocalAppColors.current.surface,
            title = { Text(backupL.confirm_restore, color = LocalAppColors.current.danger) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = String.format(Locale.ENGLISH, backupL.confirm_restore_format, selectedBackupItemForRestore!!.fileName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalAppColors.current.text
                    )
                    OutlinedTextField(
                        value = restoreConfirmInput,
                        onValueChange = { restoreConfirmInput = it },
                        label = { Text(backupL.type_restore_prompt) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val item = selectedBackupItemForRestore!!
                        showRestoreBackupConfirmDialog = false
                        restoreConfirmInput = ""
                        vm.restoreV2WithSavedPasswords(
                            context,
                            item.fileUri,
                            onRequireManualPassword = {
                                pendingUri = item.fileUri
                                passwordDialogMode = "restore"
                            },
                            onRestart = { restartApp() }
                        )
                    },
                    enabled = isRestoreConfirmValid
                ) { Text(backupL.restore_now, color = LocalAppColors.current.danger) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showRestoreBackupConfirmDialog = false
                    selectedBackupItemForRestore = null
                    restoreConfirmInput = ""
                }) { Text(L.general.cancel) }
            }
        )
    }

    if (showDeleteBackupConfirmDialog && selectedBackupItemForDelete != null) {
        val isDeleteConfirmValid = deleteBackupConfirmInput.trim().equals("حذف", ignoreCase = true) ||
                                    deleteBackupConfirmInput.trim().equals("DELETE", ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                showDeleteBackupConfirmDialog = false
                selectedBackupItemForDelete = null
                deleteBackupConfirmInput = ""
            },
            containerColor = LocalAppColors.current.surface,
            title = { Text(backupL.confirm_delete_backup, color = LocalAppColors.current.danger) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = String.format(Locale.ENGLISH, backupL.confirm_delete_backup_format, selectedBackupItemForDelete!!.fileName),
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalAppColors.current.text
                    )
                    OutlinedTextField(
                        value = deleteBackupConfirmInput,
                        onValueChange = { deleteBackupConfirmInput = it },
                        label = { Text(backupL.type_delete_prompt) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val item = selectedBackupItemForDelete!!
                        showDeleteBackupConfirmDialog = false
                        deleteBackupConfirmInput = ""
                        try {
                            val doc = DocumentFile.fromSingleUri(context, item.fileUri)
                            doc?.delete()
                            refreshTrigger++
                        } catch (e: Exception) {
                            // ignore
                        }
                    },
                    enabled = isDeleteConfirmValid
                ) { Text(backupL.delete_permanently, color = LocalAppColors.current.danger) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDeleteBackupConfirmDialog = false
                    selectedBackupItemForDelete = null
                    deleteBackupConfirmInput = ""
                }) { Text(L.general.cancel) }
            }
        )
    }

    if (showDeleteLegacyConfirmDialog) {
        val isDeleteConfirmValid = deleteConfirmInput.trim().equals("حذف", ignoreCase = true) || 
                                   deleteConfirmInput.trim().equals("DELETE", ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                showDeleteLegacyConfirmDialog = false
                deleteConfirmInput = ""
            },
            containerColor = LocalAppColors.current.surface,
            title = {
                Text(backupL.confirm_delete_legacy, color = LocalAppColors.current.danger)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = backupL.confirm_delete_legacy_desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalAppColors.current.text
                    )
                    OutlinedTextField(
                        value = deleteConfirmInput,
                        onValueChange = { deleteConfirmInput = it },
                        label = { Text(backupL.type_delete_prompt) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteLegacyConfirmDialog = false
                        deleteConfirmInput = ""
                        vm.deleteLegacyCopies()
                    },
                    enabled = isDeleteConfirmValid
                ) { Text(backupL.delete_permanently, color = LocalAppColors.current.danger) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteLegacyConfirmDialog = false
                        deleteConfirmInput = ""
                    }
                ) { Text(L.general.cancel) }
            }
        )
    }

    if (passwordDialogMode != null) {
        val isRestore = passwordDialogMode == "restore"
        val isPasswordValid = if (isRestore) {
            passwordInput.isNotEmpty()
        } else {
            passwordInput.length >= 4
        }

        AlertDialog(
            onDismissRequest = {
                passwordDialogMode = null
                passwordInput = ""
                confirmPasswordInput = ""
                pendingUri = null
            },
            containerColor = LocalAppColors.current.surface,
            title = {
                Text(
                    when (passwordDialogMode) {
                        "export" -> backupL.json_export_password
                        "restore" -> backupL.legacy_v1_password
                        else -> backupL.setup_backup_password
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        if (isRestore) backupL.enter_legacy_password_desc else backupL.enter_export_password_desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = LocalAppColors.current.textMuted
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(L.authGroup.password) },
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val mode = passwordDialogMode
                        val pwd = passwordInput
                        val uri = pendingUri
                        when (mode) {
                            "export" -> uri?.let { vm.exportData(context, it, pwd) }
                            "restore" -> uri?.let { vm.restoreData(it, pwd) }
                        }
                        passwordDialogMode = null
                        passwordInput = ""
                        confirmPasswordInput = ""
                        pendingUri = null
                    },
                    enabled = isPasswordValid
                ) { Text(L.general.confirm) }
            },
            dismissButton = {
                TextButton(onClick = {
                    passwordDialogMode = null
                    passwordInput = ""
                    confirmPasswordInput = ""
                    pendingUri = null
                }) { Text(L.general.cancel) }
            }
        )
    }
}

@Composable
fun AutoBackupCard(vm: SettingsVm, onRequestSetupBackup: () -> Unit) {
    val context = LocalContext.current
    val enabled by vm.autoBackupV2Enabled.collectAsState()
    val autoSuccessTime by vm.autoBackupLastSuccessTime.collectAsState()
    val autoError by vm.autoBackupLastError.collectAsState()
    val L = LocalStrings.current
    val backupL = L.backupGroup

    val lastAutoSuccessStr = if (autoSuccessTime == 0L) {
        L.syncHealthGroup.never_pushed
    } else {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ENGLISH).format(Date(autoSuccessTime))
    }
    
    AOClinicCard {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(backupL.daily_auto_backup, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                    Text(backupL.daily_2am, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.primary)
                    Text("${L.syncHealthGroup.last_push}: $lastAutoSuccessStr", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                    if (!autoError.isNullOrBlank()) {
                        Text(text = "Error: $autoError", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.danger)
                    }
                    Text(backupL.retention_policy_desc, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                }
                Switch(
                    checked = enabled, 
                    onCheckedChange = { isEnabled ->
                        if (isEnabled) {
                            if (!vm.hasBackupPassword() || vm.getBackupTreeUri() == null) {
                                onRequestSetupBackup()
                            } else {
                                vm.setAutoBackupV2Enabled(context, true)
                            }
                        } else {
                            vm.setAutoBackupV2Enabled(context, false)
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LocalAppColors.current.primary,
                        checkedTrackColor = LocalAppColors.current.primary.copy(alpha = 0.15f)
                    )
                )
            }
            
            AOClinicButton(
                text = backupL.allow_background_work,
                variant = ButtonVariant.GHOST,
                onClick = {
                    val intent = Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    try {
                        context.startActivity(intent)
                    } catch (e: Exception) {
                        // ignore
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun StatusLogSection(lastStatus: String?) {
    val L = LocalStrings.current
    val backupL = L.backupGroup
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = backupL.status_log,
            style = MaterialTheme.typography.labelSmall,
            color = LocalAppColors.current.textMuted,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 8.dp)
        )
        
        AOClinicCard {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (lastStatus != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(lastStatus, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                        Text(L.syncHealthGroup.just_now, style = MonoStyle.copy(fontSize = 9.sp, color = LocalAppColors.current.textMuted))
                    }
                    HorizontalDivider(color = LocalAppColors.current.outline)
                }
                
                repeat(2) { i ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(L.syncHealthGroup.local_database_check, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                        Text(L.syncHealthGroup.system_idle, style = MonoStyle.copy(fontSize = 9.sp, color = LocalAppColors.current.textMuted))
                    }
                    if (i < 1) HorizontalDivider(color = LocalAppColors.current.outline)
                }
            }
        }
    }
}
