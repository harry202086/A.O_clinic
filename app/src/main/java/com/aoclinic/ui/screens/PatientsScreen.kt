package com.aoclinic.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.*
import com.aoclinic.system.UserRole
import com.aoclinic.system.SyncStatus
import com.aoclinic.ui.theme.*
import com.aoclinic.ui.components.*
import kotlinx.coroutines.launch
import android.content.Intent
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PatientsScreen(
    onAdd: () -> Unit,
    onOpenPatient: (String) -> Unit,
    drawerState: DrawerState? = null,
    syncStatus: SyncStatus = SyncStatus.SYNCED,
    initialWalletsOnly: Boolean = false,
    vm: PatientsVm = hiltViewModel()
) {
    val userProfile by vm.userProfile.collectAsState()

    LaunchedEffect(initialWalletsOnly) {
        if (initialWalletsOnly) {
            vm.setSmartFilter(PatientFilter.WITH_WALLET)
        }
    }
    
    // Role-based Language
    val isDoctor = userProfile?.role == UserRole.OWNER || userProfile?.role == UserRole.SPECIALIST
    val strings = if (isDoctor) EnglishStrings else ArabicStrings
    
    CompositionLocalProvider(LocalStrings provides strings) {
        val L = LocalStrings.current
        val scope = rememberCoroutineScope()
        val context = LocalContext.current
        val query by vm.query.collectAsState()
        val patients by vm.patients.collectAsState()
        val selectedFilter by vm.selectedSmartFilter.collectAsState()
        val stats by vm.stats.collectAsState()

        GlassBackground {
            Scaffold(
                containerColor = Color.Transparent,
                topBar = {
                    MainTopBar(
                        title = L.patients,
                        date = "${stats.totalPatients} ${L.patient}",
                        isSynced = syncStatus == SyncStatus.SYNCED,
                        onMenuClick = { scope.launch { drawerState?.open() } },
                        actions = {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.horizontalGradient(listOf(AOColors.AccentBlue, AOColors.AccentPurple)))
                                    .clickable { onAdd() }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AOClinicText(
                                    text = "+ ${L.add}",
                                    fontSize = 10,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.Black
                                )
                            }
                        }
                    )
                },
                floatingActionButton = {
                    Box(
                        modifier = Modifier
                            .padding(bottom = 16.dp, end = 16.dp)
                            .size(56.dp)
                            .shadow(
                                elevation = 24.dp,
                                shape = CircleShape,
                                spotColor = AOColors.AccentBlue.copy(alpha = 0.35f),
                                ambientColor = AOColors.AccentBlue.copy(alpha = 0.35f)
                            )
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(AOColors.AccentBlue, AOColors.AccentPurple)))
                            .clickable { onAdd() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("+", fontSize = 24.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            ) { pad ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(pad)
                ) {
                    // Search Bar
                    AOClinicTextField(
                        value = query,
                        onValueChange = { vm.setQuery(it) },
                        label = L.search_patient,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        leadingIcon = { Icon(Icons.Rounded.Search, null, tint = Color.White.copy(0.4f)) }
                    )

                    // Filter Chips Row
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(PatientFilter.entries.toTypedArray()) { filter ->
                            val isActive = selectedFilter == filter
                            val label = when(filter) {
                                PatientFilter.ALL -> L.all_patients
                                PatientFilter.WITH_DEBT -> L.with_debt
                                PatientFilter.NO_VISIT_30 -> L.not_visited
                                PatientFilter.WITH_WALLET -> L.wallet
                                PatientFilter.VIP -> "VIP ✦"
                                else -> if (strings == ArabicStrings) filter.labelAr else filter.label
                            }

                            Box(
                                modifier = Modifier
                                    .clip(ShapeChip)
                                    .background(if (isActive) AOColors.AccentBlue else GlassDesign.SurfaceColor)
                                    .then(if (!isActive) Modifier.border(0.5.dp, Color.White.copy(0.05f), ShapeChip) else Modifier)
                                    .clickable { vm.setSmartFilter(filter) }
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                AOClinicText(
                                    text = label,
                                    color = if (isActive) Color.Black else TextSecondary,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 12
                                )
                            }
                        }
                    }

                    // Patients List
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 100.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (patients.isEmpty()) {
                            item {
                                if (query.isNotBlank()) {
                                    EmptyState(
                                        emoji = "🔍",
                                        title = "No results for '${query}'",
                                        onAction = { vm.setQuery("") },
                                        actionLabel = "Clear"
                                    )
                                } else {
                                    EmptyState(
                                        emoji = "👥",
                                        title = L.no_patients,
                                        actionLabel = L.no_patients_action,
                                        onAction = onAdd
                                    )
                                }
                            }
                        } else {
                            items(patients, key = { it.patient.id }) { model ->
                                val patient = model.patient
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = {
                                        if (it == SwipeToDismissBoxValue.EndToStart) {
                                            scope.launch {
                                                val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${patient.phone}"))
                                                context.startActivity(intent)
                                            }
                                            false // Don't actually dismiss the card
                                        } else false
                                    }
                                )

                                SwipeToDismissBox(
                                    state = dismissState,
                                    backgroundContent = {
                                        val direction = dismissState.dismissDirection
                                        val color = if (direction == SwipeToDismissBoxValue.EndToStart) {
                                            AOColors.Success
                                        } else {
                                            Color.Transparent
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clip(RoundedCornerShape(GlassDesign.RowCornerRadius))
                                                .background(color)
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.CenterEnd
                                        ) {
                                            if (direction == SwipeToDismissBoxValue.EndToStart) {
                                                Icon(
                                                    Icons.Rounded.Phone,
                                                    contentDescription = "Call",
                                                    tint = Color.White
                                                )
                                            }
                                        }
                                    },
                                    enableDismissFromStartToEnd = false
                                ) {
                                    RedesignedPatientCard(
                                        model = model,
                                        isDoctor = isDoctor,
                                        onClick = { onOpenPatient(patient.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RedesignedPatientCard(model: PatientDisplayModel, isDoctor: Boolean, onClick: () -> Unit) {
    val patient = model.patient
    val L = LocalStrings.current
    val accentColor = when {
        model.totalDebt > 0.1 -> AOColors.MoneyNegative
        model.walletBalance > 0.1 -> AOColors.MoneyNeutral
        else -> AOColors.Success
    }

    AOClinicCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        accentColor = accentColor,
        containerColor = GlassDesign.SurfaceColorLight
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            // Avatar
            val initials = patient.name.split(" ").filter { it.isNotBlank() }.take(2).map { it.first() }.joinToString("").uppercase()
            val avatarColor = remember(patient.name) {
                val colors = listOf(AOColors.AccentBlue, AOColors.AccentPurple, AOColors.AccentPink, AOColors.Primary, AOColors.MoneyNeutral)
                colors[patient.name.length % colors.size]
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(ShapeAvatar)
                    .background(avatarColor.copy(alpha = 0.15f))
                    .border(0.5.dp, avatarColor.copy(alpha = 0.3f), ShapeAvatar),
                contentAlignment = Alignment.Center
            ) {
                AOClinicText(
                    text = initials,
                    color = avatarColor,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14
                )
            }

            Spacer(Modifier.width(16.dp))

            // Info
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AOClinicText(
                        text = patient.name,
                        fontSize = 12,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    if (patient.tags.contains("VIP", ignoreCase = true)) {
                        Spacer(Modifier.width(6.dp))
                        AOClinicText("✦", color = AOColors.Gold, fontSize = 10)
                    }
                }
                
                val dateStr = if (model.lastVisitDate > 0) {
                    SimpleDateFormat("dd/MM", Locale.getDefault()).format(Date(model.lastVisitDate))
                } else "N/A"
                
                AOClinicText(
                    text = "${patient.age}y · ${L.last_visit} $dateStr",
                    fontSize = 10,
                    color = TextSecondary
                )

                // Medical Alerts Row
                if (isDoctor && (patient.hasHeartDisease || patient.hasAllergy || patient.isOnBloodThinners || 
                    patient.hasDiabetes || patient.hasHepatitis || patient.hasPregnancy)) {
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (patient.hasHeartDisease) AlertIcon(Icons.Rounded.Favorite, Color(0xFFF87171))
                        if (patient.hasAllergy) AlertIcon(Icons.Rounded.Warning, Color(0xFFFBBF24))
                        if (patient.isOnBloodThinners) AlertIcon(Icons.Rounded.InvertColors, Color(0xFFEF4444))
                        if (patient.hasDiabetes) AlertIcon(Icons.Rounded.CrisisAlert, Color(0xFF60A5FA))
                        if (patient.hasHepatitis) AlertIcon(Icons.Rounded.Shield, Color(0xFF10B981))
                        if (patient.hasPregnancy) AlertIcon(Icons.Rounded.ChildCare, Color(0xFFF472B6))
                    }
                }
            }

            // Financials
            Column(horizontalAlignment = Alignment.End) {
                val amount = when {
                    model.totalDebt > 0.1 -> model.totalDebt
                    model.walletBalance > 0.1 -> model.walletBalance
                    else -> 0.0
                }
                
                val label = when {
                    model.totalDebt > 0.1 -> L.debt
                    model.walletBalance > 0.1 -> L.balance
                    else -> L.settled
                }

                Text(
                    text = "${amount.toInt()}",
                    style = MonoStyle.copy(
                        fontSize = 16.sp,
                        color = accentColor
                    )
                )
                AOClinicText(
                    text = label,
                    fontSize = 9,
                    color = accentColor.copy(alpha = 0.8f),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun AlertIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color) {
    Icon(
        imageVector = icon,
        contentDescription = null,
        tint = color,
        modifier = Modifier.size(12.dp)
    )
}
