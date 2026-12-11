package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.SyncConflictDao
import com.aoclinic.data.db.SyncConflictEntity
import com.aoclinic.data.sync.SyncTables
import com.aoclinic.domain.ConflictResolver
import com.aoclinic.domain.ResolutionChoice
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncWorker
import com.aoclinic.ui.components.AOClinicCard
import com.aoclinic.ui.components.DetailTopBar
import com.aoclinic.ui.theme.AOClinicText
import com.aoclinic.ui.theme.v2.LocalAppColors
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
interface PendingPushDaoEntryPoint {
    fun pendingPushDao(): PendingPushDao
    fun syncConflictDao(): SyncConflictDao
    fun sessionManager(): SessionManager
    fun syncManager(): com.aoclinic.system.SyncManager
    fun conflictResolver(): ConflictResolver
}

@Composable
fun SyncReviewScreen(
    onBack: () -> Unit,
    viewModel: SyncReviewViewModel = run {
        val context = LocalContext.current
        val entryPoint = remember {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                PendingPushDaoEntryPoint::class.java
            )
        }
        viewModel {
            SyncReviewViewModel(
                pendingPushDao = entryPoint.pendingPushDao(),
                syncConflictDao = entryPoint.syncConflictDao(),
                sessionManager = entryPoint.sessionManager(),
                syncManager = entryPoint.syncManager(),
                conflictResolver = entryPoint.conflictResolver()
            ) {
                SyncWorker.enqueue(context)
            }
        }
    }
) {
    val items by viewModel.reviewableItems.collectAsState()
    val conflicts by viewModel.conflicts.collectAsState()
    val resolvingIds by viewModel.resolvingIds.collectAsState()
    val deniedMsg by viewModel.deniedMessage.collectAsState()
    val message by viewModel.message.collectAsState()
    var itemToDiscard by remember { mutableStateOf<String?>(null) }
    var selectedConflictForDetail by remember { mutableStateOf<SyncConflictEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearMessage()
        }
    }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }

    Scaffold(
        topBar = {
            DetailTopBar(
                title = "Sync Review",
                onBack = onBack
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = LocalAppColors.current.background
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (deniedMsg != null) {
                    AOClinicCard(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AOClinicText(
                                text = deniedMsg ?: "",
                                isTitle = true,
                                fontSize = 16,
                                color = LocalAppColors.current.text
                            )
                        }
                    }
                }

                if (items.isEmpty() && conflicts.isEmpty()) {
                    Box(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        AOClinicText(
                            text = "No items need review",
                            color = LocalAppColors.current.textMuted,
                            fontSize = 16
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (items.isNotEmpty()) {
                            item {
                                AOClinicText(
                                    text = "Pending Review Items",
                                    isTitle = true,
                                    fontSize = 16,
                                    color = LocalAppColors.current.text
                                )
                            }
                            items(items, key = { "item_" + it.id }) { push ->
                                AOClinicCard(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        AOClinicText(
                                            text = "Collection: ${push.collection}",
                                            isTitle = true,
                                            fontSize = 16,
                                            color = LocalAppColors.current.text
                                        )
                                        AOClinicText(
                                            text = "Document ID: ${push.documentId}",
                                            color = LocalAppColors.current.textMuted,
                                            fontSize = 14
                                        )
                                        AOClinicText(
                                            text = "Status: ${push.status}",
                                            color = LocalAppColors.current.danger,
                                            fontSize = 13,
                                            fontWeight = FontWeight.Bold
                                        )
                                        AOClinicText(
                                            text = "Created: ${dateFormat.format(Date(push.createdAt))}",
                                            color = LocalAppColors.current.textMuted,
                                            fontSize = 12
                                        )

                                        Spacer(Modifier.height(8.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = { viewModel.retry(push.id) },
                                                colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                AOClinicText("Retry", color = LocalAppColors.current.onPrimary, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { itemToDiscard = push.id },
                                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalAppColors.current.danger),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                AOClinicText("Discard", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (conflicts.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AOClinicText(
                                        text = "Conflicts",
                                        isTitle = true,
                                        fontSize = 18,
                                        color = LocalAppColors.current.text
                                    )
                                    Surface(
                                        shape = CircleShape,
                                        color = LocalAppColors.current.danger
                                    ) {
                                        AOClinicText(
                                            text = "${conflicts.size}",
                                            color = LocalAppColors.current.background,
                                            fontSize = 12,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            items(conflicts, key = { "conflict_" + it.id }) { conflict ->
                                ConflictRowCard(
                                    conflict = conflict,
                                    isResolving = resolvingIds.contains(conflict.id),
                                    onResolve = { keep -> viewModel.resolve(conflict.id, keep) },
                                    onClickDetail = { selectedConflictForDetail = conflict }
                                )
                            }
                        }
                    }
                }
            }

            if (itemToDiscard != null) {
                AlertDialog(
                    onDismissRequest = { itemToDiscard = null },
                    title = { AOClinicText("Discard Item", isTitle = true) },
                    text = { AOClinicText("Are you sure you want to discard this pending push item? This cannot be undone.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                itemToDiscard?.let { viewModel.discard(it) }
                                itemToDiscard = null
                            }
                        ) {
                            AOClinicText("Discard", color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            onClick = { itemToDiscard = null }
                        ) {
                            AOClinicText("Cancel", color = LocalAppColors.current.text)
                        }
                    },
                    containerColor = LocalAppColors.current.surface
                )
            }

            if (selectedConflictForDetail != null) {
                ConflictDetailDialog(
                    conflict = selectedConflictForDetail!!,
                    isResolving = resolvingIds.contains(selectedConflictForDetail!!.id),
                    onResolve = { keep ->
                        viewModel.resolve(selectedConflictForDetail!!.id, keep)
                        selectedConflictForDetail = null
                    },
                    onDismiss = { selectedConflictForDetail = null }
                )
            }
        }
    }
}

@Composable
private fun ConflictRowCard(
    conflict: SyncConflictEntity,
    isResolving: Boolean,
    onResolve: (ResolutionChoice) -> Unit,
    onClickDetail: () -> Unit
) {
    val friendlyCol = SyncTables.friendlyName(conflict.collection)
    AOClinicCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClickDetail() }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AOClinicText(
                    text = "Collection: $friendlyCol",
                    isTitle = true,
                    fontSize = 16,
                    color = LocalAppColors.current.text
                )
                AOClinicText(
                    text = "Doc ID: ${conflict.docId}",
                    fontSize = 13,
                    color = LocalAppColors.current.textMuted
                )
            }

            AOClinicText(
                text = "Tap to view field-by-field comparison",
                fontSize = 12,
                color = LocalAppColors.current.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onResolve(ResolutionChoice.LOCAL) },
                    enabled = !isResolving,
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary),
                    modifier = Modifier.weight(1f)
                ) {
                    AOClinicText("Keep mine", color = LocalAppColors.current.onPrimary, fontSize = 13, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = { onResolve(ResolutionChoice.REMOTE) },
                    enabled = !isResolving,
                    colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.danger, contentColor = LocalAppColors.current.background),
                    modifier = Modifier.weight(1f)
                ) {
                    AOClinicText("Keep cloud version", color = LocalAppColors.current.background, fontSize = 13, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ConflictDetailDialog(
    conflict: SyncConflictEntity,
    isResolving: Boolean,
    onResolve: (ResolutionChoice) -> Unit,
    onDismiss: () -> Unit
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
        ?: "Patient #${conflict.docId}"

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

    val dateDiff = localAppt?.date != remoteAppt?.date
    val statusDiff = localAppt?.contactStatus != remoteAppt?.contactStatus
    val nextStepDiff = localAppt?.nextStep != remoteAppt?.nextStep
    val notesDiff = localAppt?.notes != remoteAppt?.notes
    val completedDiff = localAppt?.isCompleted != remoteAppt?.isCompleted
    val deletedDiff = localAppt?.isDeleted != remoteAppt?.isDeleted
    val updatedAtDiff = localAppt?.updatedAt != remoteAppt?.updatedAt

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AOClinicText(
                    text = "Conflict Details: $patientName",
                    isTitle = true,
                    fontSize = 18,
                    color = LocalAppColors.current.text
                )

                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConflictCopyBlock(
                        modifier = Modifier.weight(1f),
                        title = "On this phone",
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
                    ConflictCopyBlock(
                        modifier = Modifier.weight(1f),
                        title = "From the other phone",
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { onResolve(ResolutionChoice.LOCAL) },
                        enabled = !isResolving,
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        AOClinicText("Keep mine", color = LocalAppColors.current.onPrimary, fontSize = 13, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = { onResolve(ResolutionChoice.REMOTE) },
                        enabled = !isResolving,
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.danger, contentColor = LocalAppColors.current.background),
                        modifier = Modifier.weight(1f)
                    ) {
                        AOClinicText("Keep cloud version", color = LocalAppColors.current.background, fontSize = 13, fontWeight = FontWeight.Bold)
                    }
                }

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    AOClinicText("Close", color = LocalAppColors.current.text)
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
            .background(LocalAppColors.current.surfaceAlt)
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        AOClinicText(
            text = title,
            isTitle = true,
            fontSize = 14,
            color = LocalAppColors.current.primary,
            fontWeight = FontWeight.Bold
        )

        val dateStr = if (appt != null && appt.date > 0) dateFormat.format(Date(appt.date)) else "-"
        AOClinicText(
            text = "Date: $dateStr",
            fontSize = 12,
            color = LocalAppColors.current.text,
            fontWeight = if (dateDiff) FontWeight.Bold else FontWeight.Normal
        )

        AOClinicText(
            text = "Status: ${appt?.contactStatus ?: "-"}",
            fontSize = 12,
            color = LocalAppColors.current.text,
            fontWeight = if (statusDiff) FontWeight.Bold else FontWeight.Normal
        )

        AOClinicText(
            text = "Next step: ${appt?.nextStep?.ifBlank { "-" } ?: "-"}",
            fontSize = 12,
            color = LocalAppColors.current.text,
            fontWeight = if (nextStepDiff) FontWeight.Bold else FontWeight.Normal
        )

        AOClinicText(
            text = "Notes: ${appt?.notes?.ifBlank { "-" } ?: "-"}",
            fontSize = 12,
            color = LocalAppColors.current.text,
            fontWeight = if (notesDiff) FontWeight.Bold else FontWeight.Normal
        )

        val completedStr = if (appt?.isCompleted == true) "Completed" else "Not completed"
        AOClinicText(
            text = "Completed: $completedStr",
            fontSize = 12,
            color = LocalAppColors.current.text,
            fontWeight = if (completedDiff) FontWeight.Bold else FontWeight.Normal
        )

        val deletedStr = if (appt?.isDeleted == true) "Deleted" else "Active"
        AOClinicText(
            text = "Deleted: $deletedStr",
            fontSize = 12,
            color = LocalAppColors.current.text,
            fontWeight = if (deletedDiff) FontWeight.Bold else FontWeight.Normal
        )

        val updatedStr = if (appt != null && appt.updatedAt > 0) dateFormat.format(Date(appt.updatedAt)) else "-"
        AOClinicText(
            text = "Updated: $updatedStr",
            fontSize = 11,
            color = LocalAppColors.current.textMuted,
            fontWeight = if (updatedAtDiff) FontWeight.Bold else FontWeight.Normal
        )
    }
}
