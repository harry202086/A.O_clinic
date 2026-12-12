package com.aoclinic.ui.screens

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.domain.AnalyticsTrendMetric
import com.aoclinic.domain.FinancialAnalyticsSnapshot
import com.aoclinic.domain.StatisticsTimeRange
import com.aoclinic.domain.displayLabel
import com.aoclinic.system.ReportExportManagerEntryPoint
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinancialCenterScreen(
    onBack: () -> Unit,
    onOpenDoctorRevenue: (String) -> Unit,
    onOpenPatientProfile: (String) -> Unit,
    onOpenExpenses: () -> Unit,
    onOpenDebtors: () -> Unit,
    drawerState: DrawerState? = null
) {
    val vm: FinancialAnalyticsVm = hiltViewModel()
    val snapshot by vm.snapshot.collectAsState()
    val timeRange by vm.timeRange.collectAsState()
    val trendMetric by vm.trendMetric.collectAsState()
    val userProfile by vm.userProfile.collectAsState()
    val isEnglish = userProfile?.role != UserRole.ASSISTANT
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) }
    val tabs = if (isEnglish) {
        listOf("Overview", "Daily Settlement", "Analytics")
    } else {
        listOf("نظرة عامة", "التسوية اليومية", "التحليلات")
    }

    if (snapshot.isLoading) {
        LoadingScreen()
        return
    }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            MainTopBar(
                date = SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(Date()),
                title = if (isEnglish) "Financial & Analytics Center" else "مركز الإدارة المالية والتحليلات",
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
            // TABS ROW
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = LocalAppColors.current.surface,
                contentColor = LocalAppColors.current.primary,
                edgePadding = 16.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, fontWeight = FontWeight.Bold, color = if (selectedTab == index) LocalAppColors.current.primary else LocalAppColors.current.textMuted) }
                    )
                }
            }

            when (selectedTab) {
                0 -> ExecutiveOverviewTab(snapshot, timeRange, vm, isEnglish, onOpenExpenses, onOpenDebtors)
                1 -> DailySettlementTab(onOpenPatientProfile, drawerState)
                2 -> AnalyticsTab(snapshot, trendMetric, vm, isEnglish, onOpenDebtors)
            }
        }
    }
}

@Composable
fun ExecutiveOverviewTab(
    snapshot: FinancialAnalyticsSnapshot,
    timeRange: StatisticsTimeRange,
    vm: FinancialAnalyticsVm,
    isEnglish: Boolean,
    onOpenExpenses: () -> Unit,
    onOpenDebtors: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            ExecutivePeriodSelector(
                selectedRange = timeRange,
                onRangeChange = { vm.setRange(it) },
                onPrevious = { vm.moveToPreviousPeriod() },
                onNext = { vm.moveToNextPeriod() },
                isEnglish = isEnglish
            )
        }

        item {
            ExecutiveSnapshotSection(snapshot, onOpenExpenses)
        }

        item {
            PeriodOutstandingCard(snapshot, isEnglish)
        }

        item {
            CurrentPatientDebtCard(snapshot, isEnglish, onOpenDebtors)
        }

        item {
            MultiSeriesFinancialTrendCard(snapshot, isEnglish)
        }
    }
}

@Composable
fun ExecutivePeriodSelector(
    selectedRange: StatisticsTimeRange,
    onRangeChange: (StatisticsTimeRange) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    isEnglish: Boolean
) {
    AOClinicCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEnglish) "PERIOD NAVIGATION" else "تنقل الفترات",
                    style = MaterialTheme.typography.labelSmall,
                    color = LocalAppColors.current.primary,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onPrevious, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ChevronLeft, null, tint = LocalAppColors.current.primary)
                    }
                    IconButton(onClick = onNext, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.primary)
                    }
                }
            }

            val ranges = listOf(
                StatisticsTimeRange.DAY to (if (isEnglish) "Day" else "يوم"),
                StatisticsTimeRange.WEEK to (if (isEnglish) "Week" else "أسبوع"),
                StatisticsTimeRange.MONTH to (if (isEnglish) "Month" else "شهر"),
                StatisticsTimeRange.YEAR to (if (isEnglish) "Year" else "سنة")
            )

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ranges.forEach { (range, label) ->
                    val isSelected = selectedRange == range
                    Surface(
                        onClick = { onRangeChange(range) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (isSelected) Cyan else LocalAppColors.current.surfaceAlt,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) Color.Black else LocalAppColors.current.text,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ExecutiveSnapshotSection(snapshot: FinancialAnalyticsSnapshot, onOpenExpenses: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SnapshotCard(label = "Production", amount = snapshot.production, color = LocalAppColors.current.primary, modifier = Modifier.weight(1f))
            SnapshotCard(label = "Collections", amount = snapshot.collections, color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
            SnapshotCard(label = "Discounts", amount = snapshot.discounts, color = LocalAppColors.current.warning, modifier = Modifier.weight(1f))
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SnapshotCard(
                label = "Expenses",
                amount = snapshot.expenses,
                color = LocalAppColors.current.danger,
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpenExpenses)
            )
            SnapshotCard(label = "Net Income", amount = snapshot.netIncome, color = LocalAppColors.current.success, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun SnapshotCard(label: String, amount: Double, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.2f))
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${amount.toInt()}",
                style = MonoStyle.copy(fontSize = 14.sp, color = color, fontWeight = FontWeight.Bold)
            )
            Text(
                text = label,
                color = color.copy(alpha = 0.8f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun PeriodOutstandingCard(snapshot: FinancialAnalyticsSnapshot, isEnglish: Boolean) {
    AOClinicCard(containerColor = LocalAppColors.current.surface) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isEnglish) "Period Outstanding Balance" else "المستحقات المتبقية للفترة", fontWeight = FontWeight.Bold, color = LocalAppColors.current.warning, fontSize = 14.sp)
                MoneyText(snapshot.periodOutstanding, style = MaterialTheme.typography.titleMedium.copy(color = LocalAppColors.current.warning, fontWeight = FontWeight.Bold))
            }
            Text(
                text = if (isEnglish) "Uncollected production minus discounts within the selected period window." else "الإنتاج غير المحصل ناقص الخصومات خلال نافذة الفترة المحددة.",
                color = LocalAppColors.current.textMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun CurrentPatientDebtCard(snapshot: FinancialAnalyticsSnapshot, isEnglish: Boolean, onOpenDebtors: () -> Unit) {
    AOClinicCard(
        modifier = Modifier.clickable(onClick = onOpenDebtors)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(if (isEnglish) "Current Patient Debt" else "إجمالي ديون المرضى الحالية", fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger, fontSize = 14.sp)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MoneyText(snapshot.currentPatientDebt, style = MaterialTheme.typography.titleMedium.copy(color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold))
                    Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted, modifier = Modifier.size(16.dp))
                }
            }
            Text(
                text = if (isEnglish) "Current cumulative patient balance across all active treatments (Current State, not period movement)." else "رصيد مديونية المرضى التراكمي الحالي (حالة حالية وليس حركة خلال الفترة).",
                color = LocalAppColors.current.textMuted,
                fontSize = 11.sp
            )
        }
    }
}

@Composable
fun MultiSeriesFinancialTrendCard(snapshot: FinancialAnalyticsSnapshot, isEnglish: Boolean) {
    val production = snapshot.production
    val collections = snapshot.collections
    val expenses = snapshot.expenses
    val netIncome = snapshot.netIncome

    val maxVal = maxOf(production, collections, expenses, abs(netIncome), 1.0)

    AOClinicCard {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = if (isEnglish) "MULTI-SERIES FINANCIAL TREND (SELECTED PERIOD)" else "الاتجاه المالي متعدد السلاسل (الفترة المحددة)",
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.textMuted,
                fontWeight = FontWeight.Bold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                SeriesLegendItem(label = if (isEnglish) "Production" else "الإنتاج", value = production.toInt().toString(), color = LocalAppColors.current.primary)
                SeriesLegendItem(label = if (isEnglish) "Collections" else "التحصيل", value = collections.toInt().toString(), color = LocalAppColors.current.success)
                SeriesLegendItem(label = if (isEnglish) "Expenses" else "المصروفات", value = expenses.toInt().toString(), color = LocalAppColors.current.danger)
                SeriesLegendItem(label = if (isEnglish) "Net Income" else "صافي الدخل", value = netIncome.toInt().toString(), color = LocalAppColors.current.success)
            }

            HorizontalDivider(color = LocalAppColors.current.outline, thickness = 0.5.dp)

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SeriesBarRow(label = if (isEnglish) "Production" else "الإنتاج", amount = production, max = maxVal, color = LocalAppColors.current.primary)
                SeriesBarRow(label = if (isEnglish) "Collections" else "التحصيل", amount = collections, max = maxVal, color = LocalAppColors.current.success)
                SeriesBarRow(label = if (isEnglish) "Expenses" else "المصروفات", amount = expenses, max = maxVal, color = LocalAppColors.current.danger)
                SeriesBarRow(label = if (isEnglish) "Net Income" else "صافي الدخل", amount = netIncome, max = maxVal, color = LocalAppColors.current.success)
            }
        }
    }
}

@Composable
fun SeriesLegendItem(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
            Text(text = value, style = MonoStyle.copy(fontSize = 13.sp, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold))
        }
        Text(text = label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = LocalAppColors.current.textMuted)
    }
}

@Composable
fun SeriesBarRow(label: String, amount: Double, max: Double, color: Color) {
    val fraction = (amount / max).toFloat().coerceIn(0.01f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
            Text(text = "${amount.toInt()} EGP", style = MonoStyle.copy(fontSize = 11.sp, color = color, fontWeight = FontWeight.Bold))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(CircleShape)
                .background(LocalAppColors.current.outline)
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
fun DailySettlementTab(
    onOpenPatientProfile: (String) -> Unit,
    drawerState: DrawerState?
) {
    DailySettlementContent(
        onOpenPatientProfile = onOpenPatientProfile
    )
}

@Composable
fun AnalyticsTab(
    snapshot: FinancialAnalyticsSnapshot,
    trendMetric: AnalyticsTrendMetric,
    vm: FinancialAnalyticsVm,
    isEnglish: Boolean,
    onOpenDebtors: () -> Unit
) {
    val production = snapshot.production
    val collections = snapshot.collections
    val discounts = snapshot.discounts
    val collectionRate = if ((production - discounts) > 0) (collections / (production - discounts) * 100).toInt() else 0

    // Period Comparison diffs
    val prodDiff = production - snapshot.prevProduction
    val prodDiffPct = if (snapshot.prevProduction > 0) (prodDiff / snapshot.prevProduction * 100).toInt() else 0

    val collDiff = collections - snapshot.prevCollections
    val collDiffPct = if (snapshot.prevCollections > 0) (collDiff / snapshot.prevCollections * 100).toInt() else 0

    val expDiff = snapshot.expenses - snapshot.prevExpenses
    val expDiffPct = if (snapshot.prevExpenses > 0) (expDiff / snapshot.prevExpenses * 100).toInt() else 0

    val netDiff = snapshot.netIncome - snapshot.prevNetIncome
    val netDiffPct = if (snapshot.prevNetIncome != 0.0) (netDiff / abs(snapshot.prevNetIncome) * 100).toInt() else 0
    val scope = rememberCoroutineScope()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. PERIOD COMPARISON SECTION
        item {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isEnglish) "PERIOD COMPARISON (VS PREVIOUS EQUIVALENT)" else "مقارنة الفترات (مقابل الفترة السابقة المماثلة)",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )
                    ComparisonRow(label = if (isEnglish) "Production" else "الإنتاج", current = production, diff = prodDiff, pct = prodDiffPct, isEnglish = isEnglish)
                    ComparisonRow(label = if (isEnglish) "Collections" else "التحصيل", current = collections, diff = collDiff, pct = collDiffPct, isEnglish = isEnglish)
                    ComparisonRow(label = if (isEnglish) "Expenses" else "المصروفات", current = snapshot.expenses, diff = expDiff, pct = expDiffPct, isEnglish = isEnglish, isExpense = true)
                    ComparisonRow(label = if (isEnglish) "Net Income" else "صافي الدخل", current = snapshot.netIncome, diff = netDiff, pct = netDiffPct, isEnglish = isEnglish)
                }
            }
        }

        // 2. FINANCIAL TREND WORKSPACE WITH METRIC SELECTOR
        item {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isEnglish) "CANONICAL FINANCIAL TREND" else "الاتجاه المالي المعتمد",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )

                    // Trend Metric Selector Row
                    val metrics = listOf(
                        AnalyticsTrendMetric.PRODUCTION to (if (isEnglish) "Production" else "الإنتاج"),
                        AnalyticsTrendMetric.COLLECTIONS to (if (isEnglish) "Collections" else "التحصيل"),
                        AnalyticsTrendMetric.EXPENSES to (if (isEnglish) "Expenses" else "المصروفات"),
                        AnalyticsTrendMetric.NET_INCOME to (if (isEnglish) "Net Income" else "صافي الدخل")
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(metrics) { (m, label) ->
                            val isSelected = trendMetric == m
                            Surface(
                                onClick = { vm.setTrendMetric(m) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (isSelected) Cyan else LocalAppColors.current.surfaceAlt
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) Color.Black else LocalAppColors.current.text,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (snapshot.financialTrendBuckets.isEmpty()) {
                        Text(if (isEnglish) "No trend data for this period" else "لا توجد بيانات اتجاه لهذه الفترة", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    } else {
                        val maxTrendVal = snapshot.financialTrendBuckets.maxOfOrNull { abs(it.second) } ?: 1.0
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            snapshot.financialTrendBuckets.forEach { (bucket, amt) ->
                                TrendBarRow(label = bucket, amount = amt, max = maxValOf(maxTrendVal))
                            }
                        }
                    }
                }
            }
        }

        // 3. DISCOUNT TREND SECTION
        item {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isEnglish) "DISCOUNT TREND & COMPOSITION" else "اتجاه وتركيبة الخصومات",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.warning,
                        fontWeight = FontWeight.Bold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEnglish) "Total Discounts:" else "إجمالي الخصومات:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                        MoneyText(snapshot.discounts, style = MaterialTheme.typography.bodyMedium.copy(color = LocalAppColors.current.warning))
                    }
                    val discRatio = if (production > 0) (snapshot.discounts / production * 100).toInt() else 0
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEnglish) "Discount / Production Ratio:" else "نسبة الخصم / الإنتاج:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                        Text("$discRatio%", style = MonoStyle.copy(fontSize = 12.sp, color = LocalAppColors.current.warning, fontWeight = FontWeight.Bold))
                    }

                    if (snapshot.discountTrendBuckets.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(if (isEnglish) "Discount Trend Buckets" else "فترات اتجاه الخصومات", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                        val maxDisc = snapshot.discountTrendBuckets.maxOfOrNull { it.second } ?: 1.0
                        snapshot.discountTrendBuckets.forEach { (bucket, amt) ->
                            TrendBarRow(label = bucket, amount = amt, max = maxValOf(maxDisc), color = LocalAppColors.current.warning)
                        }
                    }
                }
            }
        }

        // 4. FINANCIAL PERFORMANCE & COLLECTION RATE
        item {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(
                        text = if (isEnglish) "COLLECTION EFFICIENCY & EXPENSE BREAKDOWN" else "كفاءة التحصيل وتفصيل المصروفات",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )

                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEnglish) "Period Collection Rate" else "معدل تحصيل الفترة", color = LocalAppColors.current.textMuted, fontSize = 13.sp)
                        Text(text = "$collectionRate%", style = MonoStyle.copy(fontSize = 16.sp, color = LocalAppColors.current.success, fontWeight = FontWeight.Bold))
                    }
                    Text(
                        text = if (isEnglish) "Formula: Collections / (Production - Discounts). Period movement collection efficiency ratio." else "المعادلة: التحصيلات / (الإنتاج - الخصومات). نسبة كفاءة التحصيل خلال الفترة.",
                        color = LocalAppColors.current.textMuted,
                        fontSize = 10.sp
                    )

                    HorizontalDivider(color = LocalAppColors.current.outline, thickness = 0.5.dp)

                    Text(if (isEnglish) "Expense Categories Breakdown" else "تفصيل فئات المصروفات", fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger, fontSize = 14.sp)
                    if (snapshot.expenseCategories.isEmpty()) {
                        Text(if (isEnglish) "No expenses recorded for this period" else "لا توجد مصروفات مسجلة لهذه الفترة", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    } else {
                        snapshot.expenseCategories.forEach { (category, amount) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(category, color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                MoneyText(amount, style = MaterialTheme.typography.bodyMedium.copy(color = LocalAppColors.current.danger))
                            }
                        }
                    }
                    HorizontalDivider(color = LocalAppColors.current.outline, thickness = 0.5.dp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEnglish) "Total Expenses" else "إجمالي المصروفات", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        MoneyText(snapshot.expenses, style = MaterialTheme.typography.bodyLarge.copy(color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold))
                    }
                }
            }
        }

        // 5. PAYMENT SOURCE DISTRIBUTION
        item {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isEnglish) "PAYMENT SOURCE DISTRIBUTION (EXCL. WALLET)" else "توزيع مصادر التحصيل (باستثناء المحفظة)",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.success,
                        fontWeight = FontWeight.Bold
                    )
                    if (snapshot.sourceBreakdown.isEmpty()) {
                        Text(if (isEnglish) "No payment sources recorded for this period" else "لا توجد مصادر تحصيل مسجلة لهذه الفترة", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    } else {
                        snapshot.sourceBreakdown.forEach { (source, total) ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(source.displayLabel(), color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                                Text("${total.toInt()} EGP", style = MonoStyle.copy(fontSize = 12.sp, color = LocalAppColors.current.success, fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
        }

        // 6. PATIENT FINANCIAL ANALYTICS (CURRENT DEBT & DEBTORS)
        item {
            AOClinicCard(
                modifier = Modifier.clickable(onClick = onOpenDebtors)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (isEnglish) "Patient Financial Analytics (Debt)" else "تحليلات مديونية المرضى", fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger, fontSize = 14.sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MoneyText(snapshot.currentPatientDebt, style = MaterialTheme.typography.titleMedium.copy(color = LocalAppColors.current.danger, fontWeight = FontWeight.Bold))
                            Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.textMuted, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = if (isEnglish) "Active Debtors Count: ${snapshot.activeDebtorsCount} • Average Debt: ${snapshot.averagePatientDebt.toInt()} EGP" else "عدد المدينين النشطين: ${snapshot.activeDebtorsCount} • متوسط المديونية: ${snapshot.averagePatientDebt.toInt()} جنيه",
                        color = LocalAppColors.current.textMuted,
                        fontSize = 11.sp
                    )
                    Text(
                        text = if (isEnglish) "Historical debt trend: Not enough historical data." else "الاتجاه التاريخي للمديونية: لا توجد بيانات تاريخية كافية.",
                        color = LocalAppColors.current.textMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        // 7. WALLET ANALYTICS
        item {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isEnglish) "WALLET ANALYTICS (INDEPENDENT OF COLLECTIONS)" else "تحليلات المحفظة (مستقلة عن التحصيلات)",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEnglish) "Wallet Deposits (In):" else "إيداعات المحفظة:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                        MoneyText(snapshot.walletIn, style = MaterialTheme.typography.bodyMedium.copy(color = LocalAppColors.current.primary))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEnglish) "Wallet Usage (Out):" else "استخدامات المحفظة:", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                        MoneyText(snapshot.walletOut, style = MaterialTheme.typography.bodyMedium.copy(color = LocalAppColors.current.danger))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(if (isEnglish) "Net Wallet Movement:" else "صافي حركة المحفظة:", color = LocalAppColors.current.text, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        MoneyText(snapshot.netWalletMovement, style = MaterialTheme.typography.bodyLarge.copy(color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold))
                    }
                }
            }
        }

        // 8. FACT-BASED FINANCIAL SIGNALS
        if (snapshot.signals.isNotEmpty()) {
            item {
                AOClinicCard {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isEnglish) "FACT-BASED FINANCIAL SIGNALS" else "المؤشرات المالية الموضوعية",
                            style = MaterialTheme.typography.labelSmall,
                            color = LocalAppColors.current.warning,
                            fontWeight = FontWeight.Bold
                        )
                        snapshot.signals.forEach { signal ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Info, null, tint = LocalAppColors.current.warning, modifier = Modifier.size(14.dp))
                                Text(text = signal, style = MaterialTheme.typography.bodySmall, color = LocalAppColors.current.text)
                            }
                        }
                    }
                }
            }
        }

        // 9. PRODUCTION ANALYTICS (TOP PROCEDURES WITH AVERAGE CHARGE)
        item {
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isEnglish) "PRODUCTION ANALYTICS & AVERAGE CHARGE" else "تحليلات الإنتاج ومتوسط التكلفة",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )
                    if (snapshot.topProcedures.isEmpty()) {
                        Text(if (isEnglish) "No procedures recorded for this period" else "لا توجد إجراءات مسجلة لهذه الفترة", color = LocalAppColors.current.textMuted, fontSize = 12.sp)
                    } else {
                        snapshot.topProcedures.forEach { proc ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(text = proc.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = LocalAppColors.current.text)
                                    val avgCharge = if (proc.count > 0) proc.totalRevenue / proc.count else 0.0
                                    Text(text = "Count: ${proc.count} • Avg Charge: ${avgCharge.toInt()} EGP", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    MoneyText(proc.totalRevenue, style = MonoStyle.copy(fontSize = 14.sp, color = LocalAppColors.current.primary, fontWeight = FontWeight.Bold))
                                    Text(text = "${(proc.percentage * 100).toInt()}% of prod", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = LocalAppColors.current.textMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 10. FINANCIAL EXPORT TOOLS
        item {
            val context = LocalContext.current
            val reportExportManager = remember {
                EntryPointAccessors.fromApplication(context.applicationContext, ReportExportManagerEntryPoint::class.java).reportExportManager()
            }
            AOClinicCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = if (isEnglish) "FINANCIAL EXPORT TOOLS" else "أدوات التصدير المالي",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalAppColors.current.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                val file = reportExportManager.exportFinancialPdf(snapshot)
                                if (file != null) {
                                    reportExportManager.shareFile(context, file, "application/pdf")
                                } else {
                                    Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Color.Black)
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isEnglish) "Export Financial Analytics PDF" else "تصدير تقرير التحليلات المالية PDF")
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                val file = reportExportManager.exportFinancialCSV(snapshot)
                                if (file != null) {
                                    try {
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/csv"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Share CSV"))
                                    } catch (e: Exception) {
                                        e.printStackTrace()
                                    }
                                } else {
                                    Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        border = BorderStroke(1.dp, LocalAppColors.current.primary)
                    ) {
                        Icon(Icons.Rounded.Download, null, tint = LocalAppColors.current.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isEnglish) "Export Financial Data (CSV)" else "تصدير البيانات المالية (CSV)", color = LocalAppColors.current.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendBarRow(label: String, amount: Double, max: Double, color: Color = LocalAppColors.current.primary) {
    val fraction = (amount / max).toFloat().coerceIn(0.01f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted, fontSize = 10.sp)
            Text(text = "${amount.toInt()} EGP", style = MonoStyle.copy(fontSize = 10.sp, color = color, fontWeight = FontWeight.Bold))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(LocalAppColors.current.outline)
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

private fun maxValOf(v: Double): Double = if (v > 0.0) v else 1.0

@Composable
fun ComparisonRow(label: String, current: Double, diff: Double, pct: Int, isEnglish: Boolean, isExpense: Boolean = false) {
    val diffColor = if (isExpense) {
        if (diff <= 0) LocalAppColors.current.success else LocalAppColors.current.danger
    } else {
        if (diff >= 0) LocalAppColors.current.success else LocalAppColors.current.danger
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(text = label, style = MaterialTheme.typography.bodyMedium, color = LocalAppColors.current.text, fontWeight = FontWeight.Bold)
            Text(text = "Current: ${current.toInt()} EGP", style = MaterialTheme.typography.labelSmall, color = LocalAppColors.current.textMuted)
        }
        Column(horizontalAlignment = Alignment.End) {
            val sign = if (diff > 0) "+" else ""
            Text(
                text = "$sign${diff.toInt()} EGP ($sign$pct%)",
                style = MonoStyle.copy(fontSize = 12.sp, color = diffColor, fontWeight = FontWeight.Bold)
            )
            Text(text = if (isEnglish) "vs previous period" else "مقارنة بالفترة السابقة", style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp), color = LocalAppColors.current.textMuted)
        }
    }
}
