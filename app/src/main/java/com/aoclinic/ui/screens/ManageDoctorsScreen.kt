package com.aoclinic.ui.screens

import android.content.Intent
import android.util.Log
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.repo.InvitationModel
import com.aoclinic.data.repo.InvitationsUiState
import com.aoclinic.system.UserProfile
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ManageDoctorsScreen(
    onBack: () -> Unit,
    vm: ManageDoctorsVm = hiltViewModel()
) {
    val doctors by vm.doctors.collectAsState()
    val assistants by vm.assistants.collectAsState()
    val invitationsState by vm.pendingInvitationsState.collectAsState()
    val isLoading by vm.isLoading.collectAsState()
    val uiState by vm.uiState.collectAsState()
    val canManageStaff by vm.canManageStaff.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    val pendingCount = (invitationsState as? InvitationsUiState.Success)?.invitations?.size ?: 0

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            DetailTopBar(
                title = "Manage Staff & Invitations",
                onBack = onBack,
                actions = {
                    if (canManageStaff) {
                        IconButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Rounded.PersonAdd, null, tint = LocalAppColors.current.primary)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.Transparent,
                contentColor = LocalAppColors.current.primary,
                divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline) },
                indicator = { tabPositions ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                        color = LocalAppColors.current.primary
                    )
                }
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Doctors (${doctors.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Assistants (${assistants.size})") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Pending ($pendingCount)") }
                )
            }

            if (isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LocalAppColors.current.primary)
                }
            } else {
                when (selectedTab) {
                    0 -> {
                        if (doctors.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                EmptyState(emoji = "👨‍⚕️", title = "No doctors added")
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(doctors) { staff ->
                                    StaffCard(
                                        staff,
                                        canManage = canManageStaff,
                                        onUnlink = { vm.unlinkStaff(staff.uid) }
                                    )
                                }
                            }
                        }
                    }
                    1 -> {
                        if (assistants.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                EmptyState(emoji = "👩‍💼", title = "No assistants added")
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                items(assistants) { staff ->
                                    StaffCard(
                                        staff,
                                        canManage = canManageStaff,
                                        onUnlink = { vm.unlinkStaff(staff.uid) }
                                    )
                                }
                            }
                        }
                    }
                    2 -> {
                        when (val state = invitationsState) {
                            is InvitationsUiState.Loading -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = LocalAppColors.current.primary)
                                }
                            }
                            is InvitationsUiState.Error -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text("Error: ${state.message}", color = LocalAppColors.current.danger)
                                }
                            }
                            is InvitationsUiState.Success -> {
                                val list = state.invitations
                                if (list.isEmpty()) {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        EmptyState(emoji = "✉️", title = "No pending invitations")
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier.fillMaxSize(),
                                        contentPadding = PaddingValues(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(16.dp)
                                    ) {
                                        items(list) { inv ->
                                            PendingInvitationCard(
                                                invitation = inv,
                                                canManage = canManageStaff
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

    if (showAddDialog && canManageStaff) {
        AddStaffDialog(
            onDismiss = { 
                showAddDialog = false
                vm.clearStatus()
            },
            onConfirm = { email, role -> 
                Log.d("AO_INVITE_TRACE", "ManageDoctorsScreen AddStaffDialog onConfirm: email=$email, role=${role.name}")
                vm.inviteStaff(email, role)
                showAddDialog = false
            },
            uiState = uiState
        )
    }

    if (uiState.createdCredentialPayload != null) {
        val payload = uiState.createdCredentialPayload!!
        val context = LocalContext.current
        val clipboardManager = LocalClipboardManager.current
        var copied by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { vm.clearCreatedCredential() },
            containerColor = LocalAppColors.current.surface,
            title = {
                Text(
                    text = "Invitation Credential Created",
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.primary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Share this invitation credential with the invited staff member. They will need it to join the clinic.",
                        color = LocalAppColors.current.textMuted,
                        fontSize = 13.sp
                    )

                    Surface(
                        color = LocalAppColors.current.surfaceAlt,
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = payload,
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = LocalAppColors.current.warning,
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    if (copied) {
                        Text(
                            text = "Copied to clipboard!",
                            color = LocalAppColors.current.success,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(payload))
                            copied = true
                        },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, LocalAppColors.current.primary)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Copy", color = LocalAppColors.current.primary)
                    }

                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                putExtra(Intent.EXTRA_TEXT, payload)
                                type = "text/plain"
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Invitation Credential"))
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = LocalAppColors.current.background),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = LocalAppColors.current.background, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share", color = LocalAppColors.current.background, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.clearCreatedCredential() }) {
                    Text("Done", color = LocalAppColors.current.textMuted)
                }
            }
        )
    }
}

@Composable
fun StaffCard(staff: UserProfile, canManage: Boolean, onUnlink: () -> Unit) {
    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(ShapeAvatar)
                    .background(Brush.linearGradient(listOf(Cyan.copy(0.2f), Purple.copy(0.2f)))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = staff.name.ifBlank { staff.email }.take(1).uppercase(),
                    color = LocalAppColors.current.text,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            }

            Spacer(Modifier.width(16.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = staff.name.ifBlank { staff.email },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = PurpleDim,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = staff.role.name,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = Purple,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        )
                    }
                }
            }

            if (canManage) {
                IconButton(onClick = onUnlink) {
                    Icon(Icons.Rounded.PersonRemove, null, tint = LocalAppColors.current.danger.copy(0.6f), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
fun PendingInvitationCard(invitation: InvitationModel, canManage: Boolean) {
    val df = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(ShapeAvatar)
                    .background(LocalAppColors.current.warning.copy(0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Mail, null, tint = LocalAppColors.current.warning, modifier = Modifier.size(24.dp))
            }

            Spacer(Modifier.width(16.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = invitation.targetEmailNormalized,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = GoldDim,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = invitation.role,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.warning,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp
                        )
                    }
                    Text(
                        text = "Expires: ${df.format(Date(invitation.expiresAt))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.textMuted,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AddStaffDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, UserRole) -> Unit,
    uiState: StaffUiState
) {
    var email by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.ASSISTANT) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface,
        title = { Text("Invite Staff Member", color = LocalAppColors.current.text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                AOClinicTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = "Staff Email"
                )

                Text("Select Role", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(UserRole.SPECIALIST, UserRole.ASSISTANT).forEach { role ->
                        FilterChip(
                            selected = selectedRole == role,
                            onClick = { selectedRole = role },
                            label = { Text(role.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Cyan,
                                selectedLabelColor = LocalAppColors.current.background
                            )
                        )
                    }
                }
                
                if (uiState.statusMessage != null) {
                    Text(
                        uiState.statusMessage,
                        color = if (uiState.isError) LocalAppColors.current.danger else LocalAppColors.current.success,
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(email, selectedRole) },
                enabled = email.isNotBlank() && !uiState.isLoading,
                colors = ButtonDefaults.buttonColors(containerColor = Cyan)
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(Modifier.size(18.dp), color = LocalAppColors.current.background, strokeWidth = 2.dp)
                } else {
                    Text("Send Invite", color = LocalAppColors.current.background, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = LocalAppColors.current.textMuted)
            }
        }
    )
}
