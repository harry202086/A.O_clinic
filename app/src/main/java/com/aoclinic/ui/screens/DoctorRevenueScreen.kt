package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun DoctorRevenueScreen(
    doctorUid: String,
    onBack: () -> Unit,
    drawerState: DrawerState? = null
) {
    val L = LocalStrings.current
    val vm: DoctorRevenueVm = hiltViewModel()
    val scope = rememberCoroutineScope()
    
    val caseDetails by vm.caseDetails.collectAsState()
    val dailyRevenues by vm.dailyRevenues.collectAsState()
    val selectedMonth by vm.selectedMonth.collectAsState()
    val selectedDateMillis by vm.selectedDateMillis.collectAsState()

    val totalCases = dailyRevenues.sumOf { it.casesCount }
    val activeDays = dailyRevenues.size

    Scaffold(
        containerColor = Ink,
        topBar = {
            MainTopBar(
                date = SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(Date()),
                title = L.doctor_revenue,
                isSynced = true,
                onMenuClick = { scope.launch { drawerState?.open() } }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // Summary cells
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SummaryCell(label = "Total Cases", value = totalCases.toDouble(), color = Green, modifier = Modifier.weight(1f))
                SummaryCell(label = "Active Days", value = activeDays.toDouble(), color = Cyan, modifier = Modifier.weight(1f))
            }

            // Date Range selector
            DateRangeSelector(
                selectedMonth = selectedMonth,
                onMonthChange = { vm.setMonth(it.get(Calendar.MONTH), it.get(Calendar.YEAR)) }
            )

            // Cases List
            if (selectedDateMillis == null) {
                if (dailyRevenues.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        EmptyState(emoji = "📋", title = "No activity data")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(dailyRevenues) { day ->
                            DailyActivityCard(day, onClick = { vm.selectDate(day.dateMillis) })
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { vm.selectDate(null) }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Cyan)
                        }
                        Text(
                            text = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(selectedDateMillis!!)),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }

                    if (caseDetails.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            EmptyState(emoji = "📋", title = "No cases for this day")
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(caseDetails) { case ->
                                ClinicianCaseCard(case)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SummaryCell(label: String, value: Double, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Layer1,
        border = BorderStroke(0.5.dp, Edge)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value.toInt().toString(),
                style = MonoStyle.copy(fontSize = 18.sp, color = color, fontWeight = FontWeight.Black)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun DateRangeSelector(
    selectedMonth: Calendar,
    onMonthChange: (Calendar) -> Unit
) {
    val df = remember { SimpleDateFormat("MMMM yyyy", Locale.ENGLISH) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        IconButton(onClick = { 
            val newDate = selectedMonth.clone() as Calendar
            newDate.add(Calendar.MONTH, -1)
            onMonthChange(newDate)
        }) {
            Icon(Icons.Rounded.ChevronLeft, null, tint = Cyan)
        }
        
        Text(
            text = df.format(selectedMonth.time),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.ExtraBold,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        IconButton(onClick = { 
            val newDate = selectedMonth.clone() as Calendar
            newDate.add(Calendar.MONTH, 1)
            onMonthChange(newDate)
        }) {
            Icon(Icons.Rounded.ChevronRight, null, tint = Cyan)
        }
    }
}

@Composable
fun DailyActivityCard(day: ClinicianDailyActivity, onClick: () -> Unit) {
    AOClinicCard(
        onClick = onClick,
        containerColor = Layer1
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = day.date,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "${day.casesCount} procedures completed",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
            
            Surface(
                color = Green.copy(alpha = 0.15f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = "${day.casesCount} Cases",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MonoStyle.copy(fontSize = 14.sp, color = Green, fontWeight = FontWeight.Black)
                )
            }
        }
    }
}

@Composable
fun ClinicianCaseCard(case: ClinicianCaseActivity) {
    AOClinicCard(
        containerColor = Layer1
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = case.patientName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${case.procedureName} (Tooth #${case.toothNumber})",
                    style = MaterialTheme.typography.labelSmall,
                    color = Cyan
                )
            }
            
            Surface(
                color = Cyan.copy(alpha = 0.15f),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    text = case.status,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall.copy(color = Cyan, fontWeight = FontWeight.Bold)
                )
            }
        }
    }
}
