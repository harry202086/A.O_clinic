package com.aoclinic.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.domain.ProcedureType
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewVisitScreen(
    patientId: String,
    onBack: () -> Unit,
    onCreated: (String, List<ProcedureType>) -> Unit,
    vm: NewVisitVm = hiltViewModel()
) {
    val L = LocalStrings.current
    LaunchedEffect(patientId) { vm.init(patientId) }

    val patient by vm.patient.collectAsState()
    val lastVisit by vm.lastVisit.collectAsState()
    val templates by vm.templates.collectAsState()
    val selectedProcedures by vm.selectedProcedures.collectAsState()
    val proposedProcedures by vm.proposedProcedures.collectAsState()
    
    var complaint by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var initialPayment by remember { mutableStateOf("") }
    var discount by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("CASH") }
    var showPaymentFields by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = Ink,
        topBar = {
            DetailTopBar(title = L.new_visit, onBack = onBack)
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 2. PATIENT INFO strip
            item {
                patient?.let { p ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Layer1
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(ShapeAvatar)
                                    .background(Brush.linearGradient(listOf(Cyan.copy(0.2f), Purple.copy(0.2f)))),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(p.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold, color = TextPrimary)
                                lastVisit?.let { lv ->
                                    val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(lv.visitDate))
                                    Text("${L.last_visit}: $dateStr", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                }
                            }
                        }
                    }
                }
            }

            // 3. COMPLAINT FIELD
            item {
                SmartTextField(
                    value = complaint,
                    onValueChange = { complaint = it },
                    label = L.chief_complaint,
                    minLines = 3
                )
            }

            // 4. NOTES FIELD
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmartTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = L.clinical_notes,
                        minLines = 3
                    )
                    
                    if (templates.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(templates) { template ->
                                Surface(
                                    onClick = { notes += (if(notes.isEmpty()) "" else "\n") + template.content },
                                    shape = RoundedCornerShape(12.dp),
                                    color = Layer2,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Edge)
                                ) {
                                    Text(
                                        text = template.title,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Cyan
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. PROPOSED PROCEDURES section
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Plan procedures for this visit",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        fontWeight = FontWeight.Bold
                    )
                    
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        proposedProcedures.forEach { type ->
                            val isSelected = selectedProcedures.contains(type)
                            Surface(
                                onClick = { vm.toggleProcedure(type) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) Cyan else Layer1,
                                border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, Edge)
                            ) {
                                Text(
                                    text = type.name,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) Color.Black else TextPrimary
                                )
                            }
                        }
                    }
                }
            }

            // 6. INITIAL PAYMENT (optional, expandable)
            item {
                AOClinicCard(containerColor = Layer1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPaymentFields = !showPaymentFields },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Payments, null, tint = Green)
                            Spacer(Modifier.width(12.dp))
                            Text("Add initial payment?", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        }
                        Icon(
                            if (showPaymentFields) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            null,
                            tint = TextSecondary
                        )
                    }

                    AnimatedVisibility(visible = showPaymentFields) {
                        Column(
                            modifier = Modifier.padding(top = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                SmartTextField(
                                    value = initialPayment,
                                    onValueChange = { initialPayment = it },
                                    label = L.amount,
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                                SmartTextField(
                                    value = discount,
                                    onValueChange = { discount = it },
                                    label = L.discount,
                                    modifier = Modifier.weight(1f),
                                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number)
                                )
                            }
                            
                            // Method row
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf("CASH", "CARD", "WALLET").forEach { method ->
                                    val isSelected = paymentMethod == method
                                    Surface(
                                        onClick = { paymentMethod = method },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isSelected) Green.copy(0.2f) else Layer2,
                                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) Green else Edge)
                                    ) {
                                        Box(Modifier.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                                            Text(method, style = MaterialTheme.typography.labelSmall, color = if (isSelected) Green else TextSecondary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 7. SAVE BUTTON
            item {
                AOClinicButton(
                    text = L.save,
                    variant = ButtonVariant.PRIMARY,
                    loading = isLoading,
                    onClick = {
                        isLoading = true
                        vm.createVisit(
                            patientId = patientId,
                            complaint = complaint,
                            notes = notes,
                            treatmentPlan = "", 
                            prescription = "", 
                            paid = initialPayment.toDoubleOrNull() ?: 0.0,
                            discount = discount.toDoubleOrNull() ?: 0.0,
                            onCreated = { visitId, procedures ->
                                isLoading = false
                                onCreated(visitId, procedures)
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
