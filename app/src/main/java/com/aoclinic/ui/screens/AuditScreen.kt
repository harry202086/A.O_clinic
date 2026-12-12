package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.data.db.AuditLogEntity
import com.aoclinic.system.AOFormatter
import com.aoclinic.system.SessionState
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.GlobalLoadingState
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuditScreen(vm: AuditVm, onBack: () -> Unit) {
    val L = LocalStrings.current
    val logs by vm.logs.collectAsStateWithLifecycle()
    val searchQuery by vm.searchQuery.collectAsStateWithLifecycle()
    val canViewAudit by vm.canViewAudit.collectAsStateWithLifecycle()
    val session by vm.session.collectAsStateWithLifecycle()

    if (session.sessionState == SessionState.RESOLVING_SESSION || session.sessionState == SessionState.AUTHENTICATING) {
        GlobalLoadingState(message = "Verifying audit session...")
        return
    }

    if (!canViewAudit) {
        Box(Modifier.fillMaxSize().background(LocalAppColors.current.background), contentAlignment = Alignment.Center) {
            Text("Access Denied", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
        }
        return
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            TopAppBar(
                title = { Text(L.clinical_notes) }, // Reusing or adding L.audit_logs
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = null)
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { vm.setSearchQuery(it) },
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                placeholder = { Text(L.search_hint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(logs) { log ->
                    AuditLogItem(log)
                }
            }
        }
    }
}

@Composable
fun AuditLogItem(log: AuditLogEntity) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = log.action,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.primary,
                    fontSize = 16.sp
                )
                Text(
                    text = AOFormatter.formatDateTime(log.timestamp),
                    fontSize = 12.sp,
                    color = LocalAppColors.current.textMuted
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${log.entityType}: ${log.entityId}",
                fontSize = 13.sp
            )
            if (!log.oldValue.isNullOrBlank() || !log.newValue.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LocalAppColors.current.surfaceAlt)
                        .padding(8.dp)
                ) {
                    Column {
                        if (!log.oldValue.isNullOrBlank()) {
                            Text("Old: ${log.oldValue}", fontSize = 11.sp, color = LocalAppColors.current.textMuted)
                        }
                        if (!log.newValue.isNullOrBlank()) {
                            Text("New: ${log.newValue}", fontSize = 11.sp, color = LocalAppColors.current.primary)
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Device: ${log.deviceName}",
                fontSize = 10.sp,
                color = LocalAppColors.current.textMuted
            )
        }
    }
}
