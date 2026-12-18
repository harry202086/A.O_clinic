package com.aoclinic.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import kotlinx.coroutines.flow.asStateFlow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.ui.components.TopBar
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.LocalAppColors
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DoctorRevenueDetailsScreen(doctorUid: String, onBack: () -> Unit) {
    val L = LocalStrings.current
    val vm: DoctorRevenueVm = hiltViewModel()
    val doctorProfile by vm.doctorProfile.collectAsState()
    val dailyRevenues by vm.dailyRevenues.collectAsState()
    val caseDetails by vm.caseDetails.collectAsState()
    val selectedDateMillis by vm.selectedDateMillis.collectAsState()
    val selectedMonth by vm.selectedMonth.collectAsState()

    var showMonthPicker by remember { mutableStateOf(false) }

    val monthName = remember(selectedMonth) { 
        SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(selectedMonth.time) 
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            TopBar(
                title = doctorProfile?.name ?: "Clinician Activity",
                subtitle = if (selectedDateMillis != null) "Daily Breakdown" else monthName,
                onBack = {
                    if (selectedDateMillis != null) vm.selectDate(null)
                    else onBack()
                },
                actions = {
                    if (selectedDateMillis == null) {
                        IconButton(onClick = { showMonthPicker = true }) {
                            Icon(Icons.Rounded.CalendarMonth, null, tint = LocalAppColors.current.primary)
                        }
                    }
                }
            )
        }
    ) { pad ->
        Box(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(LocalAppColors.current.primary.copy(alpha = 0.04f), Color.Transparent),
                            center = Offset(1000f, 200f),
                            radius = 1200f
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(LocalAppColors.current.primary.copy(alpha = 0.04f), Color.Transparent),
                            center = Offset(0f, 1200f),
                            radius = 1200f
                        )
                    )
            )

            if (selectedDateMillis == null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(pad),
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.BarChart, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(12.dp))
                            Text("Daily Activity Summary".uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Black, color = LocalAppColors.current.textMuted, letterSpacing = 1.sp)
                        }
                    }

                    item {
                        val totalCases = dailyRevenues.sumOf { it.casesCount }
                        val activeDays = dailyRevenues.size

                        Row(
                            Modifier
                                .fillMaxWidth()
                                .background(LocalAppColors.current.primary.copy(.08f), RoundedCornerShape(16.dp))
                                .border(1.dp, LocalAppColors.current.primary.copy(.2f), RoundedCornerShape(16.dp))
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Total cases this month", color = LocalAppColors.current.textMuted, fontSize = 11.sp)
                                Text("$totalCases",
                                    fontWeight = FontWeight.Black, fontSize = 22.sp,
                                    color = LocalAppColors.current.primary)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Active days", color = LocalAppColors.current.textMuted, fontSize = 11.sp)
                                Text("$activeDays", fontWeight = FontWeight.Black,
                                    fontSize = 22.sp, color = LocalAppColors.current.text)
                            }
                        }
                    }

                    if (dailyRevenues.isEmpty()) {
                        item { Box(Modifier.fillMaxWidth().padding(top = 80.dp), contentAlignment = Alignment.Center) { 
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Rounded.SentimentDissatisfied, null, modifier = Modifier.size(64.dp), tint = LocalAppColors.current.text.copy(0.1f))
                                Spacer(Modifier.height(16.dp))
                                Text("No activity data found for this period.", color = LocalAppColors.current.textMuted)
                            }
                        } }
                    }
                    items(dailyRevenues, key = { it.dateMillis }) { day ->
                        Surface(
                            onClick = { vm.selectDate(day.dateMillis) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(28.dp),
                            color = LocalAppColors.current.surfaceAlt.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, LocalAppColors.current.outline)
                        ) {
                            Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(day.date, fontWeight = FontWeight.Black, fontSize = 17.sp, color = LocalAppColors.current.text)
                                    Text("${day.casesCount} Cases Completed", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                }
                                Surface(color = LocalAppColors.current.primary.copy(alpha = 0.15f), shape = RoundedCornerShape(12.dp)) {
                                    Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Text("${day.casesCount} Cases", fontWeight = FontWeight.Black, color = LocalAppColors.current.primary)
                                        Spacer(Modifier.width(8.dp))
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = LocalAppColors.current.primary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                val dateStr = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.ENGLISH).format(Date(selectedDateMillis!!))
                Column(Modifier.fillMaxSize().padding(pad).padding(20.dp)) {
                    Text(dateStr, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Black, color = LocalAppColors.current.text)
                    Text("Detailed case breakdown", style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.textMuted)
                    Spacer(Modifier.height(24.dp))
                    
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                            .background(LocalAppColors.current.success.copy(.08f), RoundedCornerShape(14.dp))
                            .border(1.dp, LocalAppColors.current.success.copy(.2f), RoundedCornerShape(14.dp))
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Day Total Cases", color = LocalAppColors.current.textMuted, fontSize = 11.sp)
                        Text("${caseDetails.size}",
                            fontWeight = FontWeight.Black, fontSize = 20.sp,
                            color = LocalAppColors.current.success)
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 100.dp)) {
                        items(caseDetails) { case ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(24.dp),
                                color = LocalAppColors.current.surfaceAlt.copy(alpha = 0.4f),
                                border = BorderStroke(1.dp, LocalAppColors.current.outline)
                            ) {
                                Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(case.patientName, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = LocalAppColors.current.text)
                                        Text(if (case.toothNumber == 0) "${case.procedureName} ${L.procedureGroup.general_parenthetical}" else "${case.procedureName} (Tooth #${case.toothNumber})", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.primary)
                                    }
                                    Surface(color = LocalAppColors.current.success.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                        Text(case.status, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.success)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showMonthPicker) {
            val months = listOf("January","February","March","April","May","June",
                "July","August","September","October","November","December")
            var tempMonth by remember { mutableStateOf(selectedMonth.get(Calendar.MONTH)) }
            var tempYear by remember { mutableStateOf(selectedMonth.get(Calendar.YEAR)) }

            ModalBottomSheet(
                onDismissRequest = { showMonthPicker = false },
                containerColor = LocalAppColors.current.surface,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            ) {
                Column(Modifier.padding(24.dp).padding(bottom = 32.dp)) {
                    Text("Select Month", style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Black, color = LocalAppColors.current.text)
                    Spacer(Modifier.height(20.dp))

                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(onClick = { tempYear-- }) {
                            Icon(Icons.Rounded.ChevronLeft, null, tint = LocalAppColors.current.textMuted)
                        }
                        Text("$tempYear", fontWeight = FontWeight.Black,
                            fontSize = 20.sp, color = LocalAppColors.current.text)
                        IconButton(onClick = { tempYear++ }) {
                            Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted)
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    val rows = months.chunked(3)
                    rows.forEach { rowMonths ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowMonths.forEach { month ->
                                val idx = months.indexOf(month)
                                val sel = tempMonth == idx
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .background(
                                            if (sel) LocalAppColors.current.primary.copy(.2f) else LocalAppColors.current.surfaceAlt,
                                            RoundedCornerShape(12.dp)
                                        )
                                        .border(1.dp,
                                            if (sel) LocalAppColors.current.primary.copy(.5f) else LocalAppColors.current.outline,
                                            RoundedCornerShape(12.dp))
                                        .clickable { tempMonth = idx }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(month.take(3),
                                        color = if (sel) LocalAppColors.current.primary else LocalAppColors.current.text,
                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                                        fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = { vm.setMonth(tempMonth, tempYear); showMonthPicker = false },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = LocalAppColors.current.primary, contentColor = LocalAppColors.current.onPrimary)
                    ) { Text("Select", fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}
