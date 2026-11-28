package com.aoclinic.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.domain.ClinicalAnalyticsSnapshot
import com.aoclinic.domain.StatisticsTimeRange
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClinicalAnalyticsScreen(
    onBack: () -> Unit,
    drawerState: DrawerState? = null
) {
    val vm: ClinicalAnalyticsVm = hiltViewModel()
    val snapshot by vm.snapshot.collectAsState()
    val timeRange by vm.timeRange.collectAsState()
    val canViewAnalytics by vm.canViewAnalytics.collectAsState()
    val scope = rememberCoroutineScope()

    if (!canViewAnalytics) {
        Box(modifier = Modifier.fillMaxSize().background(Ink), contentAlignment = Alignment.Center) {
            Text("Access Denied: Clinical Analytics capability required.", color = Red, fontWeight = FontWeight.Bold)
        }
        return
    }

    if (snapshot.isLoading) {
        LoadingScreen()
        return
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            MainTopBar(
                date = SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(Date()),
                title = "Clinical & Patient Analytics Workspace",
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
            // Synchronized Period Selector
            ClinicalPeriodSelector(
                selectedRange = timeRange,
                onRangeChange = { vm.setRange(it) },
                onPrevious = { vm.moveToPreviousPeriod() },
                onNext = { vm.moveToNextPeriod() }
            )

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // 1. PATIENT ACTIVITY & PATIENT ACTIVITY TREND
                item {
                    AOClinicCard(containerColor = Layer1) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("PATIENT ACTIVITY", style = MaterialTheme.typography.labelSmall, color = Cyan, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MiniMetricCard("Total Patients", snapshot.totalPatients.toString(), Cyan, Modifier.weight(1f))
                                MiniMetricCard("New Patients", snapshot.newPatients.toString(), Green, Modifier.weight(1f))
                                MiniMetricCard("Returning", snapshot.returningPatients.toString(), Gold, Modifier.weight(1f))
                                MiniMetricCard("Active", snapshot.activePatients.toString(), Success, Modifier.weight(1f))
                            }

                            if (snapshot.patientActivityTrendBuckets.isNotEmpty()) {
                                HorizontalDivider(color = Edge, thickness = 0.5.dp)
                                Text("Patient Activity Trend (Active Patients / Bucket)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                val maxP = snapshot.patientActivityTrendBuckets.maxOfOrNull { it.second } ?: 1.0
                                snapshot.patientActivityTrendBuckets.forEach { (bucket, count) ->
                                    TrendBarRow(label = bucket, amount = count, max = maxP, color = Success)
                                }
                            }
                        }
                    }
                }

                // 2. CLINICAL ACTIVITY & CLINICAL ACTIVITY TREND
                item {
                    AOClinicCard(containerColor = Layer1) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("CLINICAL ACTIVITY", style = MaterialTheme.typography.labelSmall, color = Cyan, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Encounters (Visits):", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.encounters.toString(), style = MonoStyle.copy(color = TextPrimary, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Procedures Performed:", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.proceduresPerformed.toString(), style = MonoStyle.copy(color = Cyan, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Procedures / Encounter:", color = TextSecondary, fontSize = 12.sp)
                                val pPerE = if (snapshot.encounters > 0) String.format(Locale.ENGLISH, "%.2f", snapshot.proceduresPerEncounter) else "N/A"
                                Text(pPerE, style = MonoStyle.copy(color = Success, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Encounters / Active Patient:", color = TextSecondary, fontSize = 12.sp)
                                val ePerP = if (snapshot.activePatients > 0) String.format(Locale.ENGLISH, "%.2f", snapshot.encountersPerPatient) else "N/A"
                                Text(ePerP, style = MonoStyle.copy(color = Gold, fontWeight = FontWeight.Bold))
                            }

                            if (snapshot.clinicalTrendBuckets.isNotEmpty()) {
                                HorizontalDivider(color = Edge, thickness = 0.5.dp)
                                Text("Clinical Activity Trend (Encounters / Bucket)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                val maxE = snapshot.clinicalTrendBuckets.maxOfOrNull { it.second } ?: 1.0
                                snapshot.clinicalTrendBuckets.forEach { (bucket, count) ->
                                    TrendBarRow(label = bucket, amount = count, max = maxE, color = Cyan)
                                }
                            }
                        }
                    }
                }

                // 3. PROCEDURE ANALYTICS & PROCEDURE TREND
                item {
                    AOClinicCard(containerColor = Layer1) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("PROCEDURE ANALYTICS (CLINICAL COUNTS)", style = MaterialTheme.typography.labelSmall, color = Cyan, fontWeight = FontWeight.Bold)
                            if (snapshot.topClinicalProcedures.isEmpty()) {
                                Text("No clinical activity for this period.", color = TextTertiary, fontSize = 12.sp)
                            } else {
                                snapshot.topClinicalProcedures.forEach { proc ->
                                    val avgCharge = if (proc.count > 0) proc.totalRevenue / proc.count else 0.0
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column {
                                            Text(proc.name, color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            Text("Avg Charge: ${avgCharge.toInt()} EGP", color = TextTertiary, fontSize = 10.sp)
                                        }
                                        Text("${proc.count} performed (${(proc.percentage * 100).toInt()}%)", style = MonoStyle.copy(color = Cyan, fontWeight = FontWeight.Bold))
                                    }
                                }
                            }

                            if (snapshot.procedureTrendBuckets.isNotEmpty()) {
                                HorizontalDivider(color = Edge, thickness = 0.5.dp)
                                Text("Procedure Activity Trend (Procedures / Bucket)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                val maxProc = snapshot.procedureTrendBuckets.maxOfOrNull { it.second } ?: 1.0
                                snapshot.procedureTrendBuckets.forEach { (bucket, count) ->
                                    TrendBarRow(label = bucket, amount = count, max = maxProc, color = Cyan)
                                }
                            }
                        }
                    }
                }

                // 4. TOOTH ANALYTICS & DENTITION CLASSIFICATION
                item {
                    AOClinicCard(containerColor = Layer1) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("TOOTH ACTIVITY DISTRIBUTION & DENTITION", style = MaterialTheme.typography.labelSmall, color = Success, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Primary Dentition (51-85):", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.primaryDentitionCount.toString(), style = MonoStyle.copy(color = Gold, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Mixed Dentition (Primary + Permanent):", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.mixedDentitionCount.toString(), style = MonoStyle.copy(color = Cyan, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Permanent Dentition (11-48):", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.permanentDentitionCount.toString(), style = MonoStyle.copy(color = Success, fontWeight = FontWeight.Bold))
                            }

                            if (snapshot.proceduresByTooth.isNotEmpty()) {
                                HorizontalDivider(color = Edge, thickness = 0.5.dp)
                                Text("Most Treated Teeth", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                snapshot.proceduresByTooth.entries.take(5).forEach { (tooth, count) ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Tooth #$tooth", color = TextSecondary, fontSize = 12.sp)
                                        Text("$count procedures", style = MonoStyle.copy(color = Success, fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. TREATMENT CASE ANALYTICS & CASE TREND
                item {
                    AOClinicCard(containerColor = Layer1) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("TREATMENT CASE ANALYTICS & SCOPE", style = MaterialTheme.typography.labelSmall, color = Gold, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Active Cases (In Progress):", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.activeCases.toString(), style = MonoStyle.copy(color = Gold, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Completed Cases:", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.completedCases.toString(), style = MonoStyle.copy(color = Success, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Abandoned Cases:", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.abandonedCases.toString(), style = MonoStyle.copy(color = Red, fontWeight = FontWeight.Bold))
                            }

                            if (snapshot.casesByScope.isNotEmpty()) {
                                HorizontalDivider(color = Edge, thickness = 0.5.dp)
                                Text("Cases by Scope", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                snapshot.casesByScope.forEach { (scope, count) ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(scope, color = TextSecondary, fontSize = 12.sp)
                                        Text(count.toString(), style = MonoStyle.copy(color = Gold, fontWeight = FontWeight.Bold))
                                    }
                                }
                            }

                            if (snapshot.caseTrendBuckets.isNotEmpty()) {
                                HorizontalDivider(color = Edge, thickness = 0.5.dp)
                                Text("Treatment Case Activity Trend (Cases Started / Bucket)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                val maxC = snapshot.caseTrendBuckets.maxOfOrNull { it.second } ?: 1.0
                                snapshot.caseTrendBuckets.forEach { (bucket, count) ->
                                    TrendBarRow(label = bucket, amount = count, max = maxC, color = Gold)
                                }
                            }
                        }
                    }
                }

                // 6. RECOMMENDATION ANALYTICS & TREND
                item {
                    AOClinicCard(containerColor = Layer1) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("TREATMENT RECOMMENDATION LIFECYCLE", style = MaterialTheme.typography.labelSmall, color = Cyan, fontWeight = FontWeight.Bold)
                            if (snapshot.recommendationLifecycle.isEmpty()) {
                                Text("No recommendations for this period.", color = TextTertiary, fontSize = 12.sp)
                            } else {
                                snapshot.recommendationLifecycle.forEach { (status, count) ->
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text(status, color = TextSecondary, fontSize = 12.sp)
                                        Text(count.toString(), style = MonoStyle.copy(color = Cyan, fontWeight = FontWeight.Bold))
                                    }
                                }
                            }

                            if (snapshot.recommendationTrendBuckets.isNotEmpty()) {
                                HorizontalDivider(color = Edge, thickness = 0.5.dp)
                                Text("Recommendation Activity Trend (Created / Bucket)", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                                val maxR = snapshot.recommendationTrendBuckets.maxOfOrNull { it.second } ?: 1.0
                                snapshot.recommendationTrendBuckets.forEach { (bucket, count) ->
                                    TrendBarRow(label = bucket, amount = count, max = maxR, color = Cyan)
                                }
                            }
                        }
                    }
                }

                // 7. CLINICAL LAB ANALYTICS
                item {
                    AOClinicCard(containerColor = Layer1) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("CLINICAL LAB ANALYTICS", style = MaterialTheme.typography.labelSmall, color = Gold, fontWeight = FontWeight.Bold)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Linked Lab Orders Sent:", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.labSent.toString(), style = MonoStyle.copy(color = TextPrimary, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Delivered:", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.labDelivered.toString(), style = MonoStyle.copy(color = Success, fontWeight = FontWeight.Bold))
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Returned Orders:", color = TextSecondary, fontSize = 12.sp)
                                Text(snapshot.labReturned.toString(), style = MonoStyle.copy(color = Red, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendBarRow(label: String, amount: Double, max: Double, color: Color = Cyan) {
    val fraction = (amount / max).toFloat().coerceIn(0.01f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary, fontSize = 10.sp)
            Text(text = "${amount.toInt()} count", style = MonoStyle.copy(fontSize = 10.sp, color = color, fontWeight = FontWeight.Bold))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(Edge)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
fun ClinicalPeriodSelector(
    selectedRange: StatisticsTimeRange,
    onRangeChange: (StatisticsTimeRange) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit
) {
    val ranges = listOf(
        StatisticsTimeRange.DAY to "Today",
        StatisticsTimeRange.WEEK to "This Week",
        StatisticsTimeRange.MONTH to "This Month",
        StatisticsTimeRange.YEAR to "This Year"
    )

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrevious) {
                Icon(Icons.Rounded.ChevronLeft, null, tint = Cyan)
            }
            Text("Period Navigation", style = MaterialTheme.typography.labelSmall, color = TextSecondary, fontWeight = FontWeight.Bold)
            IconButton(onClick = onNext) {
                Icon(Icons.Rounded.ChevronRight, null, tint = Cyan)
            }
        }

        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(ranges) { (range, label) ->
                val isSelected = selectedRange == range
                Surface(
                    onClick = { onRangeChange(range) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) Cyan else Layer1,
                    border = if (isSelected) null else BorderStroke(1.dp, Edge)
                ) {
                    Text(
                        text = label,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (isSelected) Color.Black else TextPrimary,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
fun MiniMetricCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = value, style = MonoStyle.copy(fontSize = 15.sp, color = color, fontWeight = FontWeight.Bold))
            Text(text = label, color = color.copy(alpha = 0.8f), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
    }
}
