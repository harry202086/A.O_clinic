package com.aoclinic.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.components.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantAppointmentsScreen(
    onBack: () -> Unit,
    onOpenPatientProfile: (String) -> Unit,
    vm: AssistantAppointmentsVm = hiltViewModel()
) {
    val appointments by vm.todayAppointments.collectAsState()
    var selectedPatientForPayment by remember { mutableStateOf<AppointmentWithPatient?>(null) }
    val context = LocalContext.current

    val todayName = SimpleDateFormat("EEEE", Locale("ar")).format(Date())
    val todayDate = SimpleDateFormat("dd MMMM yyyy", Locale("ar")).format(Date())

    GlassBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, start = 16.dp, end = 16.dp, bottom = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.background(Color.White.copy(0.1f), CircleShape)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White)
                        }
                        
                        Column(horizontalAlignment = Alignment.End) {
                            AOClinicText(
                                text = todayName,
                                fontSize = 24,
                                fontWeight = FontWeight.Black,
                                color = Color.White
                            )
                            AOClinicText(
                                text = todayDate,
                                fontSize = 14,
                                color = Color.White.copy(0.6f)
                            )
                        }
                    }
                    
                    Spacer(Modifier.height(16.dp))
                    
                    Surface(
                        color = Color.White.copy(0.05f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Rounded.Event, null, tint = PrimaryBlue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            AOClinicText(
                                "لديك ${appointments.size} مواعيد اليوم",
                                fontSize = 14,
                                color = Color.White.copy(0.8f)
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Column(Modifier.padding(padding).fillMaxSize()) {
                if (appointments.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.EventBusy, 
                                null, 
                                tint = Color.White.copy(0.2f), 
                                modifier = Modifier.size(80.dp)
                            )
                            Spacer(Modifier.height(16.dp))
                            AOClinicText("لا توجد مواعيد مسجلة لليوم", color = Color.Gray)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(appointments) { item ->
                            AppointmentAssistantCard(
                                item = item,
                                onCall = {
                                    item.patient?.phone?.let { phone ->
                                        val uri = Uri.parse("tel:$phone")
                                        context.startActivity(Intent(Intent.ACTION_DIAL, uri))
                                    }
                                },
                                onAddPayment = { selectedPatientForPayment = item },
                                onClick = { item.patient?.id?.let { onOpenPatientProfile(it) } }
                            )
                        }
                    }
                }
            }

            selectedPatientForPayment?.let { item ->
                AssistantPaymentDialog(
                    patientName = item.patient?.name ?: "غير معروف",
                    onDismiss = { selectedPatientForPayment = null },
                    onConfirm = { amount ->
                        item.patient?.id?.let { vm.recordSessionPayment(it, amount) }
                        selectedPatientForPayment = null
                    }
                )
            }
        }
    }
}

@Composable
fun AppointmentAssistantCard(
    item: AppointmentWithPatient, 
    onCall: () -> Unit, 
    onAddPayment: () -> Unit,
    onClick: () -> Unit
) {
    val appt = item.appointment
    val time = SimpleDateFormat("h:mm", Locale("ar")).format(Date(appt.date))
    val period = SimpleDateFormat("a", Locale("ar")).format(Date(appt.date))
    
    val isPast = appt.date < System.currentTimeMillis() - 600000L // 10 mins
    val isNext = !isPast && appt.date < System.currentTimeMillis() + 3600000L
    
    val context = LocalContext.current

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (isNext) Color(0xFF3B82F6).copy(0.08f) else Color.White.copy(0.03f),
        border = BorderStroke(1.dp, if (isNext) Color(0xFF3B82F6).copy(0.25f) else Color.White.copy(0.08f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Time Badge
            Box(
                Modifier
                    .size(64.dp)
                    .background(
                        if (isNext) PrimaryBlue.copy(0.15f) else Color.White.copy(0.05f),
                        RoundedCornerShape(16.dp)
                    )
                    .border(
                        1.dp,
                        if (isNext) PrimaryBlue.copy(0.3f) else Color.White.copy(0.1f),
                        RoundedCornerShape(16.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        time, 
                        fontSize = 17.sp, 
                        fontWeight = FontWeight.Black, 
                        color = if (isNext) Color.White else Color.White.copy(0.9f),
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        period, 
                        fontSize = 9.sp, 
                        fontWeight = FontWeight.Bold, 
                        color = if (isNext) PrimaryBlue else Color.Gray
                    )
                }
            }

            // Info Section
            Column(Modifier.weight(1f)) {
                Text(
                    appt.patientName, 
                    fontSize = 16.sp, 
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isPast) Color.Gray else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                Spacer(Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (item.financeSummary != null && item.financeSummary.remaining > 0) {
                        Box(
                            Modifier
                                .background(Color(0xFFF43F5E).copy(0.12f), RoundedCornerShape(6.dp))
                                .border(1.dp, Color(0xFFF43F5E).copy(0.2f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                "متبقي: ${item.financeSummary.remaining.toInt()} ج.م",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFF43F5E)
                            )
                        }
                    } else {
                        Text(
                            "خالص",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981).copy(0.8f)
                        )
                    }

                    if (appt.nextStep.isNotBlank()) {
                        Text("•", color = Color.Gray, fontSize = 10.sp)
                        Text(
                            appt.nextStep, 
                            fontSize = 10.sp, 
                            color = Color.Gray,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Quick Actions
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                // WhatsApp or Phone
                item.patient?.phone?.let { phone ->
                    IconButton(
                        onClick = onCall,
                        modifier = Modifier.size(38.dp).background(Color.White.copy(0.06f), CircleShape)
                    ) {
                        Icon(Icons.Rounded.Phone, null, tint = Color.White.copy(0.8f), modifier = Modifier.size(18.dp))
                    }
                }

                // Add Payment
                IconButton(
                    onClick = onAddPayment,
                    modifier = Modifier
                        .size(38.dp)
                        .background(if (isNext) PrimaryBlue.copy(0.2f) else Color.White.copy(0.06f), CircleShape)
                ) {
                    Icon(
                        Icons.Rounded.AddCard, 
                        null, 
                        tint = if (isNext) Color.White else Color.White.copy(0.8f), 
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssistantPaymentDialog(patientName: String, onDismiss: () -> Unit, onConfirm: (Double) -> Unit) {
    var amount by remember { mutableStateOf("") }
    
    AlertDialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
        content = {
            AOClinicCard(
                modifier = Modifier.padding(24.dp).fillMaxWidth(0.9f)
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Surface(
                        color = PrimaryBlue.copy(0.1f),
                        shape = CircleShape,
                        modifier = Modifier.size(60.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.AccountBalanceWallet, null, tint = PrimaryBlue, modifier = Modifier.size(30.dp))
                        }
                    }
                    
                    Spacer(Modifier.height(16.dp))
                    
                    AOClinicText("إضافة دفعة مالية", fontSize = 20, fontWeight = FontWeight.Black)
                    AOClinicText(patientName, fontSize = 14, color = Color.White.copy(0.6f))
                    
                    Spacer(Modifier.height(24.dp))
                    
                    AOClinicTextField(
                        value = amount,
                        onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' } },
                        label = "المبلغ المستلم (ج.م)",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    Spacer(Modifier.height(32.dp))
                    
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AOClinicButton(
                            modifier = Modifier.weight(1f),
                            onClick = onDismiss,
                            variant = ButtonVariant.GHOST,
                            text = "إلغاء"
                        )
                        AOClinicButton(
                            modifier = Modifier.weight(1f),
                            onClick = { 
                                if (amount.isNotEmpty()) {
                                    onConfirm(amount.toDoubleOrNull() ?: 0.0) 
                                }
                            },
                            text = "تأكيد الحفظ"
                        )
                    }
                }
            }
        }
    )
}
