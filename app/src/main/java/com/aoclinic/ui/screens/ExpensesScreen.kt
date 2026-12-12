package com.aoclinic.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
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
import com.aoclinic.data.db.ExpenseEntity
import com.aoclinic.ui.components.*
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.theme.v2.LocalAppColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.aoclinic.system.ReportExportManagerEntryPoint
import dagger.hilt.android.EntryPointAccessors

@Composable
fun ExpensesScreen(
    onBack: () -> Unit,
    drawerState: DrawerState? = null,
    vm: ExpensesVm = hiltViewModel()
) {
    val L = LocalStrings.current
    val expenses by vm.expenses.collectAsState()
    val selectedMonth by vm.selectedMonth.collectAsState()
    val scope = rememberCoroutineScope()
    
    var showAddSheet by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = LocalAppColors.current.background,
        topBar = {
            val context = LocalContext.current
            val reportExportManager = remember {
                EntryPointAccessors.fromApplication(context.applicationContext, ReportExportManagerEntryPoint::class.java).reportExportManager()
            }
            MainTopBar(
                date = SimpleDateFormat("EEEE, dd MMMM", Locale.ENGLISH).format(Date()),
                title = L.expenses,
                isSynced = true,
                onMenuClick = { scope.launch { drawerState?.open() } },
                actions = {
                    IconButton(
                        onClick = {
                            scope.launch {
                                val cal = selectedMonth
                                val start = (cal.clone() as Calendar).apply {
                                    set(Calendar.DAY_OF_MONTH, 1)
                                    set(Calendar.HOUR_OF_DAY, 0)
                                    set(Calendar.MINUTE, 0)
                                    set(Calendar.SECOND, 0)
                                }.timeInMillis
                                val end = (cal.clone() as Calendar).apply {
                                    set(Calendar.DAY_OF_MONTH, cal.getActualMaximum(Calendar.DAY_OF_MONTH))
                                    set(Calendar.HOUR_OF_DAY, 23)
                                    set(Calendar.MINUTE, 59)
                                    set(Calendar.SECOND, 59)
                                }.timeInMillis
                                val cid = vm.getActiveClinicId()
                                val file = reportExportManager.exportExpensePdf(cid, start, end)
                                if (file != null) {
                                    reportExportManager.shareFile(context, file, "application/pdf")
                                } else {
                                    Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Export Expense Report PDF", tint = LocalAppColors.current.text)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddSheet = true },
                containerColor = Cyan,
                contentColor = Color.Black,
                shape = CircleShape
            ) {
                Icon(Icons.Rounded.Add, null)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            // 2. MONTH SELECTOR
            MonthSelector(
                selectedMonth = selectedMonth,
                onMonthChange = { vm.setMonth(it.get(Calendar.MONTH), it.get(Calendar.YEAR)) }
            )

            // 3. TOTAL CARD
            TotalExpensesCard(expenses)

            // 4. EXPENSES LIST
            if (expenses.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    EmptyState(emoji = "💸", title = "No expenses this month")
                }
            } else {
                val grouped = expenses.groupBy { it.category }
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    grouped.forEach { (category, list) ->
                        item {
                            ExpenseCategoryHeader(category, list.sumOf { it.amount })
                        }
                        items(list, key = { it.id }) { expense ->
                            ExpenseRow(expense, onDelete = { vm.deleteExpense(expense.id) })
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddExpenseSheet(
            onDismiss = { showAddSheet = false },
            onSave = { amount, category, note ->
                vm.addExpense(amount, category, note)
                showAddSheet = false
            }
        )
    }
}

@Composable
fun MonthSelector(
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
            Icon(Icons.Rounded.ChevronLeft, null, tint = LocalAppColors.current.primary)
        }
        
        Text(
            text = df.format(selectedMonth.time),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = LocalAppColors.current.text,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        IconButton(onClick = { 
            val newDate = selectedMonth.clone() as Calendar
            newDate.add(Calendar.MONTH, 1)
            onMonthChange(newDate)
        }) {
            Icon(Icons.Rounded.ChevronRight, null, tint = LocalAppColors.current.primary)
        }
    }
}

@Composable
fun TotalExpensesCard(expenses: List<ExpenseEntity>) {
    val total = expenses.sumOf { it.amount }
    
    AOClinicCard {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "${total.toInt()}",
                style = MonoStyle.copy(
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = LocalAppColors.current.danger
                )
            )
            Text(
                text = "TOTAL EXPENSES · EGP",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                color = LocalAppColors.current.textMuted,
                modifier = Modifier.padding(top = 4.dp)
            )
            
            // Vs last month placeholder
            Text(
                text = "vs last month: -5%", // Simplified
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.success,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

@Composable
fun ExpenseCategoryHeader(category: String, total: Double) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Surface(
            color = LocalAppColors.current.primary.copy(alpha = 0.08f),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.primary.copy(alpha = 0.2f))
        ) {
            Text(
                text = category.uppercase(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = LocalAppColors.current.primary,
                fontWeight = FontWeight.Bold
            )
        }
        
        Text(
            text = "${total.toInt()} EGP",
            style = MonoStyle.copy(fontSize = 12.sp, color = LocalAppColors.current.textMuted, fontWeight = FontWeight.Bold)
        )
    }
}

@Composable
fun ExpenseRow(expense: ExpenseEntity, onDelete: () -> Unit) {
    val df = remember { SimpleDateFormat("dd MMM", Locale.ENGLISH) }
    var showConfirmDelete by remember { mutableStateOf(false) }

    AOClinicCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(LocalAppColors.current.surfaceAlt),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when(expense.category.lowercase()) {
                        "rent" -> Icons.Rounded.Home
                        "materials" -> Icons.Rounded.Inventory
                        "salaries" -> Icons.Rounded.Badge
                        else -> Icons.AutoMirrored.Rounded.ReceiptLong
                    },
                    contentDescription = null,
                    tint = LocalAppColors.current.textMuted,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            Column(Modifier.weight(1f)) {
                Text(
                    text = expense.description.ifBlank { expense.category },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = LocalAppColors.current.text
                )
                Text(
                    text = df.format(Date(expense.date)),
                    style = MonoStyle.copy(fontSize = 10.sp, color = LocalAppColors.current.textMuted)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                MoneyText(
                    amount = expense.amount,
                    colorBySign = false,
                    style = MonoStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = LocalAppColors.current.danger)
                )
                
                IconButton(onClick = { showConfirmDelete = true }) {
                    Icon(Icons.Rounded.DeleteOutline, null, tint = LocalAppColors.current.danger.copy(0.5f), modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            title = { Text("Delete Expense?") },
            text = { Text("Are you sure you want to delete this expense record?") },
            confirmButton = {
                TextButton(onClick = { 
                    onDelete()
                    showConfirmDelete = false
                }) {
                    Text("Delete", color = LocalAppColors.current.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseSheet(
    onDismiss: () -> Unit,
    onSave: (amount: Double, category: String, note: String) -> Unit
) {
    val L = LocalStrings.current
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("General") }
    var note by remember { mutableStateOf("") }
    
    val categories = listOf("General", "Rent", "Materials", "Electricity", "Salaries", "Maintenance", "Lab", "Other")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = LocalAppColors.current.surface
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .padding(bottom = 32.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                "Add Expense",
                style = MaterialTheme.typography.headlineSmall,
                color = LocalAppColors.current.text,
                fontWeight = FontWeight.Black
            )

            SmartTextField(
                value = amount,
                onValueChange = { amount = it },
                label = L.amount,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Category", style = MaterialTheme.typography.labelMedium, color = LocalAppColors.current.textMuted)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(categories) { cat ->
                        val isSelected = category == cat
                        Surface(
                            onClick = { category = cat },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) LocalAppColors.current.primary.copy(alpha = 0.08f) else LocalAppColors.current.surfaceAlt,
                            border = if (isSelected) androidx.compose.foundation.BorderStroke(1.dp, LocalAppColors.current.primary) else null
                        ) {
                            Text(
                                text = cat,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) LocalAppColors.current.primary else LocalAppColors.current.text
                            )
                        }
                    }
                }
            }

            SmartTextField(
                value = note,
                onValueChange = { note = it },
                label = "Note (optional)"
            )

            AOClinicButton(
                text = L.save,
                variant = ButtonVariant.PRIMARY,
                enabled = amount.isNotBlank(),
                onClick = {
                    val amt = amount.toDoubleOrNull() ?: 0.0
                    onSave(amt, category, note)
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
