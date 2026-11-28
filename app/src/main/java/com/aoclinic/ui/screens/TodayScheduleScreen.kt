package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.system.UserRole
import androidx.compose.foundation.Canvas
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.domain.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodayScheduleScreen(
    onBack: () -> Unit,
    onOpenPatientProfile: (String, String?) -> Unit,
    vm: AssistantAppointmentsVm = hiltViewModel()
) {
    val todayApps by vm.todayAppointments.collectAsState()
    val userProfile by vm.userProfile.collectAsState()
    val isArabic = userProfile?.role == UserRole.ASSISTANT || userProfile?.role == UserRole.RECEPTION
    val L = LocalStrings.current
    val actionErrorMessage by vm.errorMessage.collectAsState()

    Scaffold(
        containerColor = Color(0xFF070B14),
        topBar = {
            TopBar(
                title = L.today_schedule,
                subtitle = SimpleDateFormat("EEEE, d MMMM", Locale.ENGLISH).format(Date()),
                onBack = onBack
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize()) {
            // Background Decorative
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFF6366F1).copy(0.05f), Color.Transparent)),
                    radius = size.width,
                    center = Offset(size.width, 0f)
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(Color(0xFFF59E0B).copy(0.04f), Color.Transparent)),
                    radius = size.width,
                    center = Offset(0f, size.height)
                )
            }

            Column(Modifier.fillMaxSize().padding(pad)) {
                // Today Summary Row
                if (todayApps.isNotEmpty()) {
                    val remaining = todayApps.count { !it.appointment.isCompleted && it.appointment.date > System.currentTimeMillis() }
                    val done = todayApps.count { it.appointment.isCompleted || it.appointment.date <= System.currentTimeMillis() }
                    
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        SummaryChip(Modifier.weight(1f), if(isArabic) "الإجمالي" else "Total", todayApps.size.toString(), PrimaryBlue)
                        SummaryChip(Modifier.weight(1f), if(isArabic) "متبقي" else "Remaining", remaining.toString(), WarningAmber)
                        SummaryChip(Modifier.weight(1f), if(isArabic) "تم الكشف" else "Done", done.toString(), SuccessEmerald)
                    }
                }

                if (todayApps.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Rounded.EventBusy, null, modifier = Modifier.size(80.dp), tint = Color.White.copy(0.05f))
                            Spacer(Modifier.height(16.dp))
                            Text(L.no_apps_today, color = Color.Gray, fontWeight = FontWeight.SemiBold)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(20.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(todayApps, key = { _, item -> item.appointment.id }) { index, item ->
                            ModernAppointmentCard(
                                item = item,
                                isArabic = isArabic,
                                vm = vm,
                                onClick = { onOpenPatientProfile(item.appointment.patientId, item.appointment.id) }
                            )
                        }
                        item { Spacer(Modifier.height(100.dp)) }
                    }
                }
            }

            actionErrorMessage?.let { msg ->
                AlertDialog(
                    onDismissRequest = { vm.clearErrorMessage() },
                    title = { Text("تنبيه", color = Color.White, fontWeight = FontWeight.Bold) },
                    text = { Text(msg, color = Color.White) },
                    confirmButton = {
                        TextButton(onClick = { vm.clearErrorMessage() }) {
                            Text("موافق", color = Cyan)
                        }
                    },
                    containerColor = Layer1
                )
            }
        }
    }
}

@Composable
fun SummaryChip(modifier: Modifier, label: String, value: String, color: Color) {
    Surface(
        modifier = modifier,
        color = color.copy(0.08f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(0.15f))
    ) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, color = color, fontWeight = FontWeight.Black, fontSize = 18.sp, fontFamily = FontFamily.Monospace)
            Text(label, color = Color.Gray, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun ModernAppointmentCard(
    item: AppointmentWithPatient,
    isArabic: Boolean,
    vm: AssistantAppointmentsVm,
    onClick: () -> Unit
) {
    val appt = item.appointment
    val timeStr = SimpleDateFormat("h:mm", Locale.ENGLISH).format(Date(appt.date))
    val period = SimpleDateFormat("a", Locale.ENGLISH).format(Date(appt.date))
    
    val style = when (appt.contactStatus) {
        "ARRIVED" -> BadgeStyle.PRESENT
        "COMPLETED" -> BadgeStyle.DONE
        else -> BadgeStyle.UPCOMING
    }
    
    val isNow = appt.contactStatus == "ARRIVED"
    val isPast = appt.contactStatus == "COMPLETED"
    
    val context = LocalContext.current

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = if (isNow) Color(0xFF3B82F6).copy(0.08f) else Color.White.copy(0.03f),
        border = BorderStroke(1.dp, if (isNow) Color(0xFF3B82F6).copy(0.25f) else Color.White.copy(0.08f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Time Section
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(65.dp)) {
                    Text(
                        timeStr, 
                        fontWeight = FontWeight.Black, 
                        fontSize = 18.sp, 
                        color = if (isNow) Color.White else if (isPast) Color.Gray else Color.White.copy(0.9f),
                        fontFamily = FontFamily.Monospace
                    )
                    Text(
                        period, 
                        fontSize = 10.sp, 
                        fontWeight = FontWeight.Bold, 
                        color = if (isNow) PrimaryBlue else Color.Gray
                    )
                }

                Box(Modifier.width(1.dp).height(40.dp).background(Color.White.copy(0.06f)).padding(horizontal = 12.dp))
                Spacer(Modifier.width(12.dp))

                // Patient Info
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            appt.patientName, 
                            fontWeight = FontWeight.ExtraBold, 
                            fontSize = 15.sp, 
                            color = if (isPast) Color.Gray else Color.White
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(style = style)
                    }
                    
                    if (appt.nextStep.isNotBlank()) {
                        Text(
                            appt.nextStep, 
                            fontSize = 11.sp, 
                            color = Color.Gray, 
                            maxLines = 1,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                // Quick Actions
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.patient?.phone?.let { phone ->
                        // Call
                        IconButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                context.startActivity(intent)
                            },
                            modifier = Modifier.size(36.dp).background(Color.White.copy(0.05f), CircleShape)
                        ) {
                            Icon(Icons.Rounded.Phone, null, tint = Color.White.copy(0.7f), modifier = Modifier.size(16.dp))
                        }
                    }
                    
                    Icon(
                        Icons.Rounded.ChevronRight, 
                        null, 
                        tint = Color.White.copy(0.2f), 
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            if (appt.contactStatus != "COMPLETED") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    if (appt.contactStatus != "ARRIVED") {
                        OutlinedButton(
                            onClick = { vm.markAppointmentStatus(appt.id, "ARRIVED") },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(8.dp),
                            border = BorderStroke(1.dp, SuccessEmerald),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.HowToReg, null,
                                Modifier.size(14.dp), tint = SuccessEmerald)
                            Spacer(Modifier.width(4.dp))
                            Text("Arrived", color = SuccessEmerald, fontSize = 12.sp)
                        }
                    } else {
                        Spacer(Modifier.weight(1f))
                    }

                    OutlinedButton(
                        onClick = { vm.markAppointmentStatus(appt.id, "COMPLETED") },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, PrimaryBlue),
                        contentPadding = PaddingValues(vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null,
                            Modifier.size(14.dp), tint = PrimaryBlue)
                        Spacer(Modifier.width(4.dp))
                        Text("Done", color = PrimaryBlue, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
