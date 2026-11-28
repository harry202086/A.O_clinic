package com.aoclinic.ui.screens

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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.components.*
import com.aoclinic.domain.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun StatisticsScreen(
    onBack: () -> Unit,
    onOpenDoctorRevenue: (String) -> Unit,
    onOpenPatientProfile: (String) -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenDebtors: () -> Unit,
    drawerState: DrawerState? = null
) {
    val L = LocalStrings.current
    val vm: StatisticsVm = hiltViewModel()
    val stats by vm.stats.collectAsState()
    val timeRange by vm.timeRange.collectAsState()
    val scope = rememberCoroutineScope()

    if (stats.isLoading) {
        LoadingScreen()
        return
    }

    Scaffold(
        containerColor = Ink,
        topBar = {
            MainTopBar(
                date = SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(Date()),
                title = L.statistics,
                isSynced = true,
                onMenuClick = { scope.launch { drawerState?.open() } }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // 2. TIME RANGE SELECTOR
            item {
                TimeRangeSelector(
                    selectedRange = timeRange,
                    onRangeChange = { vm.setRange(it) }
                )
            }

            // 3. HERO METRIC
            item {
                HeroProductionCard(
                    totalProduction = stats.selectedPeriodGrossIncome,
                    totalCollections = stats.totalCollections
                )
            }

            // 4. STATS GRID
            item {
                StatsGrid(stats, onOpenExpenses = onOpenExpenses)
            }

            // 5. PRODUCTION CHART
            item {
                ProductionBarChart(
                    trend = stats.monthlyTrend,
                    title = if (L.app_name == "AO Clinic") "PRODUCTION TREND" else "اتجاه الإنتاج"
                )
            }

            // 6. TOP PROCEDURES LIST
            item {
                TopProceduresList(stats)
            }
        }
    }
}

@Composable
fun TimeRangeSelector(
    selectedRange: StatisticsTimeRange,
    onRangeChange: (StatisticsTimeRange) -> Unit
) {
    val ranges = listOf(
        StatisticsTimeRange.WEEK to "Week",
        StatisticsTimeRange.MONTH to "Month",
        StatisticsTimeRange.YEAR to "Year"
    )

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
                border = if (isSelected) null else androidx.compose.foundation.BorderStroke(1.dp, Edge)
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

@Composable
fun HeroProductionCard(totalProduction: Double, totalCollections: Double) {
    AOClinicCard(
        containerColor = Layer1,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = "${totalProduction.toInt()}",
                style = MonoStyle.copy(
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    brush = Brush.verticalGradient(listOf(Color.White, Color.White.copy(0.6f)))
                )
            )
            Text(
                text = "TOTAL PRODUCTION · EGP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = TextSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
            
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = Edge, thickness = 0.5.dp)
            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceAround
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${totalCollections.toInt()}",
                        style = MonoStyle.copy(fontSize = 18.sp, color = Green, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "COLLECTIONS",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = TextSecondary
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val efficiency = if (totalProduction > 0) (totalCollections / totalProduction * 100).toInt() else 0
                    Text(
                        text = "$efficiency%",
                        style = MonoStyle.copy(fontSize = 18.sp, color = Cyan, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "COLLECTION %",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun StatsGrid(stats: ClinicStats, onOpenExpenses: () -> Unit = {}) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallStatCard(label = "Total Visits", value = stats.totalVisits.toString(), color = Cyan, modifier = Modifier.weight(1f))
            SmallStatCard(label = "New Patients", value = stats.totalPatients.toString(), color = Purple, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SmallStatCard(
                label = "Expenses",
                value = stats.totalCombinedExpenses.toInt().toString(),
                color = Red,
                modifier = Modifier.weight(1f),
                onClick = onOpenExpenses
            )
            SmallStatCard(label = "Net Income", value = stats.selectedPeriodNetIncome.toInt().toString(), color = Green, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun SmallStatCard(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    AOClinicCard(
        containerColor = Layer1,
        modifier = modifier.then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
    ) {
        Column {
            Text(
                text = value,
                style = MonoStyle.copy(fontSize = 20.sp, color = TextPrimary, fontWeight = FontWeight.Bold)
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
                color = color.copy(alpha = 0.8f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun ProductionBarChart(trend: List<Triple<String, Double, Double>>, title: String) {
    AOClinicCard(containerColor = Layer1) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )
        
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(100.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            val data = if (trend.isNotEmpty()) trend.map { it.second } else listOf(400.0, 600.0, 800.0, 500.0, 900.0, 700.0, 1000.0)
            val maxVal = data.maxOf { it }.coerceAtLeast(1.0)
            
            data.forEachIndexed { index, value ->
                val isToday = index == data.size - 1
                val heightFactor = (value / maxVal).toFloat().coerceIn(0.01f, 1f)
                
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = if (value > 0) {
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(heightFactor)
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(
                                    if (isToday) Brush.verticalGradient(listOf(Cyan, Cyan.copy(0.6f)))
                                    else Brush.verticalGradient(listOf(Layer3, Layer2))
                                )
                        } else {
                            Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.01f)
                                .background(Color.Transparent)
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun TopProceduresList(stats: ClinicStats) {
    val L = LocalStrings.current
    AOClinicCard(containerColor = Layer1) {
        Text(
            text = if (L.app_name == "AO Clinic") "MOST PERFORMED PROCEDURES" else "أكثر الإجراءات تنفيذاً",
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        
        if (stats.topProcedures.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (L.app_name == "AO Clinic") "No procedures recorded for this period" else "لا توجد إجراءات مسجلة لهذه الفترة",
                    color = TextTertiary,
                    fontSize = 12.sp
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                stats.topProcedures.forEach { procedure ->
                    ProcedureStatRow(
                        name = procedure.name,
                        count = procedure.count,
                        production = procedure.totalRevenue.toInt(),
                        percentage = procedure.percentage
                    )
                }
            }
        }
    }
}

@Composable
fun ProcedureStatRow(name: String, count: Int, production: Int, percentage: Float) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(text = name, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                Text(text = "$count cases", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Text(text = "$production EGP", style = MonoStyle.copy(fontSize = 12.sp, color = Cyan))
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { percentage },
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape),
            color = Cyan,
            trackColor = Edge
        )
    }
}
