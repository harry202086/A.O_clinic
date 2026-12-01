package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.SyncConflictEntity
import com.aoclinic.domain.ConflictResolver
import com.aoclinic.domain.ResolutionChoice
import com.aoclinic.system.SessionManager
import com.aoclinic.ui.components.AOClinicCard
import com.aoclinic.ui.components.DetailTopBar
import com.aoclinic.ui.theme.AOClinicText
import com.aoclinic.ui.theme.PrimaryBlue
import com.aoclinic.ui.theme.TextSecondary
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ConflictsEntryPoint {
    fun conflictResolver(): ConflictResolver
    fun sessionManager(): SessionManager
}

@Composable
fun ConflictsScreen(
    onBack: () -> Unit,
    viewModel: ConflictsVm = run {
        val context = LocalContext.current
        val entryPoint = remember {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                ConflictsEntryPoint::class.java
            )
        }
        androidx.lifecycle.viewmodel.compose.viewModel {
            ConflictsVm(
                entryPoint.conflictResolver(),
                entryPoint.sessionManager()
            )
        }
    }
) {
    val conflicts by viewModel.conflicts.collectAsState()
    val resolvingIds by viewModel.resolvingIds.collectAsState()
    val message by viewModel.message.collectAsState()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    Scaffold(
        topBar = {
            DetailTopBar(
                title = "تضاربات المزامنة",
                onBack = onBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (conflicts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    AOClinicText(
                        text = "لا توجد تضاربات معلقة",
                        color = TextSecondary,
                        fontSize = 16
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(conflicts, key = { it.id }) { conflict ->
                        ConflictCard(
                            conflict = conflict,
                            isResolving = resolvingIds.contains(conflict.id),
                            onResolve = { keep -> viewModel.resolve(conflict.id, keep) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictCard(
    conflict: SyncConflictEntity,
    isResolving: Boolean,
    onResolve: (ResolutionChoice) -> Unit
) {
    val json = remember { Json { ignoreUnknownKeys = true; encodeDefaults = true } }
    val localAppt = remember(conflict.localJson) {
        runCatching { json.decodeFromString<AppointmentEntity>(conflict.localJson) }.getOrNull()
    }
    val remoteAppt = remember(conflict.remoteJson) {
        runCatching { json.decodeFromString<AppointmentEntity>(conflict.remoteJson) }.getOrNull()
    }

    val patientName = localAppt?.patientName?.ifBlank { null }
        ?: remoteAppt?.patientName?.ifBlank { null }
        ?: "المريض #${conflict.docId}"

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    val dateDiff = localAppt?.date != remoteAppt?.date
    val statusDiff = localAppt?.contactStatus != remoteAppt?.contactStatus
    val nextStepDiff = localAppt?.nextStep != remoteAppt?.nextStep
    val notesDiff = localAppt?.notes != remoteAppt?.notes
    val completedDiff = localAppt?.isCompleted != remoteAppt?.isCompleted
    val deletedDiff = localAppt?.isDeleted != remoteAppt?.isDeleted
    val updatedAtDiff = localAppt?.updatedAt != remoteAppt?.updatedAt

    AOClinicCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AOClinicText(
                text = patientName,
                isTitle = true,
                fontSize = 18,
                color = Color.White
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Left Block: On this phone
                ConflictCopyBlock(
                    modifier = Modifier.weight(1f),
                    title = "على هذا الهاتف",
                    appt = localAppt,
                    dateFormat = dateFormat,
                    dateDiff = dateDiff,
                    statusDiff = statusDiff,
                    nextStepDiff = nextStepDiff,
                    notesDiff = notesDiff,
                    completedDiff = completedDiff,
                    deletedDiff = deletedDiff,
                    updatedAtDiff = updatedAtDiff
                )

                // Right Block: From the other phone
                ConflictCopyBlock(
                    modifier = Modifier.weight(1f),
                    title = "من الهاتف الآخر",
                    appt = remoteAppt,
                    dateFormat = dateFormat,
                    dateDiff = dateDiff,
                    statusDiff = statusDiff,
                    nextStepDiff = nextStepDiff,
                    notesDiff = notesDiff,
                    completedDiff = completedDiff,
                    deletedDiff = deletedDiff,
                    updatedAtDiff = updatedAtDiff
                )
            }

            Spacer(Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onResolve(ResolutionChoice.LOCAL) },
                    enabled = !isResolving,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.weight(1f)
                ) {
                    AOClinicText("الاحتفاظ بهذا الهاتف", color = Color.White, fontSize = 13, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { onResolve(ResolutionChoice.REMOTE) },
                    enabled = !isResolving,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                    modifier = Modifier.weight(1f)
                ) {
                    AOClinicText("الاحتفاظ بالهاتف الآخر", color = Color.White, fontSize = 13, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ConflictCopyBlock(
    modifier: Modifier = Modifier,
    title: String,
    appt: AppointmentEntity?,
    dateFormat: SimpleDateFormat,
    dateDiff: Boolean,
    statusDiff: Boolean,
    nextStepDiff: Boolean,
    notesDiff: Boolean,
    completedDiff: Boolean,
    deletedDiff: Boolean,
    updatedAtDiff: Boolean
) {
    Column(
        modifier = modifier
            .background(Color(0xFF1E293B))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AOClinicText(
            text = title,
            isTitle = true,
            fontSize = 14,
            color = PrimaryBlue,
            fontWeight = FontWeight.Bold
        )

        val dateStr = if (appt != null && appt.date > 0) dateFormat.format(Date(appt.date)) else "-"
        AOClinicText(
            text = "التاريخ: $dateStr",
            fontSize = 12,
            color = Color.White,
            fontWeight = if (dateDiff) FontWeight.Bold else FontWeight.Normal
        )

        AOClinicText(
            text = "الحالة: ${appt?.contactStatus ?: "-"}",
            fontSize = 12,
            color = Color.White,
            fontWeight = if (statusDiff) FontWeight.Bold else FontWeight.Normal
        )

        AOClinicText(
            text = "الخطوة التالية: ${appt?.nextStep?.ifBlank { "-" } ?: "-"}",
            fontSize = 12,
            color = Color.White,
            fontWeight = if (nextStepDiff) FontWeight.Bold else FontWeight.Normal
        )

        AOClinicText(
            text = "ملاحظات: ${appt?.notes?.ifBlank { "-" } ?: "-"}",
            fontSize = 12,
            color = Color.White,
            fontWeight = if (notesDiff) FontWeight.Bold else FontWeight.Normal
        )

        val completedStr = if (appt?.isCompleted == true) "مكتمل" else "غير مكتمل"
        AOClinicText(
            text = "الاكتمال: $completedStr",
            fontSize = 12,
            color = Color.White,
            fontWeight = if (completedDiff) FontWeight.Bold else FontWeight.Normal
        )

        val deletedStr = if (appt?.isDeleted == true) "محذوف" else "نشط"
        AOClinicText(
            text = "الحذف: $deletedStr",
            fontSize = 12,
            color = Color.White,
            fontWeight = if (deletedDiff) FontWeight.Bold else FontWeight.Normal
        )

        val updatedStr = if (appt != null && appt.updatedAt > 0) dateFormat.format(Date(appt.updatedAt)) else "-"
        AOClinicText(
            text = "تعديل: $updatedStr",
            fontSize = 11,
            color = TextSecondary,
            fontWeight = if (updatedAtDiff) FontWeight.Bold else FontWeight.Normal
        )
    }
}
