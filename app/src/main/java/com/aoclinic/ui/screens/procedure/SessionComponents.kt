package com.aoclinic.ui.screens.procedure

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aoclinic.domain.*
import com.aoclinic.ui.screens.ProcedureVm
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionTimelineWithFinance(
    vm: ProcedureVm,
    visitId: String,
    sessions: MutableList<TreatmentSession>,
    templates: List<String>,
    procedureType: ProcedureType,
    onNoteChange: (String) -> Unit = {},
    onDeleteSession: (Int) -> Unit = {},
    onStateChange: () -> Unit
) {
    var showLogSheet by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("Sessions Log", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = Color.White)
            }
            TextButton(onClick = { showLogSheet = -1 }) {
                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Session")
            }
        }

        sessions.forEachIndexed { index, session ->
            Surface(
                color = Color.White.copy(alpha = 0.03f),
                shape = RoundedCornerShape(16.dp),
                onClick = { showLogSheet = index }
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("${index + 1}", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                SimpleDateFormat("EEE, MMM dd, yyyy", Locale.getDefault()).format(Date(session.date)),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f)
                            )
                            if (session.isFromWallet) {
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.1f),
                                    shape = CircleShape
                                ) {
                                    Icon(Icons.Rounded.AccountBalanceWallet, null, modifier = Modifier.size(12.dp).padding(2.dp), tint = MaterialTheme.colorScheme.secondary)
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (session.notes.isBlank()) {
                                if (session.paidInSession > 0) "Payment Recorded" else "No clinical notes"
                            } else session.notes,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 2
                        )
                    }
                    if (session.paidInSession > 0 || session.labFee > 0) {
                        Column(horizontalAlignment = Alignment.End) {
                            if (session.paidInSession > 0) {
                                Text(
                                    "EGP ${session.paidInSession}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color(0xFF4ADE80),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (session.labFee > 0) {
                                Text(
                                    "Lab: ${session.labFee}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.Yellow.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                    
                    IconButton(
                        onClick = { onDeleteSession(index) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            null,
                            tint = Color.Red.copy(alpha = 0.6f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }

    if (showLogSheet != null) {
        val sessionIndex = showLogSheet!!
        val session = if (sessionIndex == -1) TreatmentSession(date = System.currentTimeMillis()) else sessions[sessionIndex]

        SessionLogSheet(
            index = sessionIndex,
            initialNote = session.notes,
            initialLabFee = session.labFee,
            initialPaid = session.paidInSession,
            vm = vm,
            visitId = visitId,
            procedureType = procedureType,
            steps = templates,
            onDismiss = { showLogSheet = null },
            onDelete = {
                vm.deleteSession(session.id)
                sessions.removeAt(sessionIndex)
                onStateChange()
                showLogSheet = null
            },
            onSave = { updatedNote, updatedPaid, updatedLab ->
                val updatedSessions = sessions.toMutableList()
                if (sessionIndex == -1) {
                    updatedSessions.add(TreatmentSession(
                        id = "SESS_" + java.util.UUID.randomUUID().toString().take(12),
                        date = System.currentTimeMillis(),
                        notes = updatedNote,
                        paidInSession = updatedPaid,
                        labFee = updatedLab
                    ))
                } else {
                    val existing = updatedSessions[sessionIndex]
                    
                    // إذا كان هناك تعديل مسح المبالغ المالية، نمسح الـ Transaction المرتبط بها أيضاً
                    if (updatedPaid < 0.01 && updatedLab < 0.01 && (existing.paidInSession > 0 || existing.labFee > 0)) {
                        vm.deleteSession(existing.id)
                    }

                    updatedSessions[sessionIndex] = existing.copy(
                        notes = updatedNote,
                        paidInSession = updatedPaid,
                        labFee = updatedLab
                    )
                }
                sessions.clear()
                sessions.addAll(updatedSessions)
                onStateChange()
                showLogSheet = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionLogSheet(
    index: Int,
    initialNote: String,
    initialLabFee: Double = 0.0,
    initialPaid: Double = 0.0,
    vm: ProcedureVm,
    visitId: String,
    procedureType: ProcedureType,
    steps: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onDelete: () -> Unit = {},
    onSave: (String, Double, Double) -> Unit
) {
    var note by remember { mutableStateOf(initialNote) }
    var labFee by remember { mutableStateOf(if(initialLabFee == 0.0) "" else initialLabFee.toString()) }
    var paidInSession by remember { mutableStateOf(if(initialPaid == 0.0) "" else initialPaid.toString()) }
    
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0F172A),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.2f)) }
        // windowInsets = WindowInsets.ime.union(WindowInsets.navigationBars)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 48.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (index == -1) "New Session" else "Edit Session #${index + 1}",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                if (index != -1) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, null, tint = Color.Red.copy(0.7f))
                    }
                }
            }

            // Finance Row (Paid & Lab)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = paidInSession,
                    onValueChange = { paidInSession = it },
                    label = { Text("Paid Cash") },
                    modifier = Modifier.weight(1f),
                    prefix = { Text("EGP ", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF4ADE80),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
                OutlinedTextField(
                    value = labFee,
                    onValueChange = { labFee = it },
                    label = { Text("Lab Fee") },
                    modifier = Modifier.weight(1f),
                    prefix = { Text("EGP ", fontSize = 11.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.Yellow,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.1f)
                    )
                )
            }

            if (steps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.FactCheck, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Treatment Steps", style = MaterialTheme.typography.labelLarge, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        steps.forEach { step ->
                            val isSelected = note.contains(step)
                            Surface(
                                onClick = {
                                    if (!isSelected) note = if (note.isBlank()) step else "$note\n$step"
                                },
                                color = if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.1f))
                            ) {
                                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (isSelected) {
                                        Icon(Icons.Rounded.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(6.dp))
                                    }
                                    Text(step, style = MaterialTheme.typography.bodySmall, color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White)
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Clinical Note") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.1f),
                    focusedContainerColor = Color.White.copy(alpha = 0.02f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.02f)
                )
            )

            Button(
                onClick = { 
                    onSave(note, paidInSession.toDoubleOrNull() ?: 0.0, labFee.toDoubleOrNull() ?: 0.0) 
                },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text("Save Session")
            }
        }
    }
}
