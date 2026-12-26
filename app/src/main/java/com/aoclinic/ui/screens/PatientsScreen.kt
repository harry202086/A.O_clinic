package com.aoclinic.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.aoclinic.data.db.PatientEntity
import com.aoclinic.domain.PatientFilter
import com.aoclinic.domain.model.v2.PatientGender
import com.aoclinic.domain.model.v2.genderFromStored
import com.aoclinic.system.SyncStatus
import com.aoclinic.system.UserRole
import com.aoclinic.ui.components.v2.*
import com.aoclinic.ui.nav.Routes
import com.aoclinic.ui.theme.ArabicStrings
import com.aoclinic.ui.theme.LocalStrings
import com.aoclinic.ui.theme.v2.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun PatientsScreen(
    onAdd: () -> Unit,
    onOpenPatient: (String) -> Unit,
    onNavigate: (String) -> Unit = {},
    drawerState: DrawerState? = null,
    syncStatus: SyncStatus = SyncStatus.SYNCED,
    initialWalletsOnly: Boolean = false,
    vm: PatientsVm = hiltViewModel()
) {
    val userProfile by vm.userProfile.collectAsState()
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val isArabic = com.aoclinic.ui.theme.v2.resolveIsArabic(com.aoclinic.LocalAppLanguage.current, configuration.locales[0].language)
    val strings = LocalStrings.current
    val L = strings.patientGroup

    LaunchedEffect(initialWalletsOnly) {
        if (initialWalletsOnly) {
            vm.setTabChip(PatientTabChip.BALANCE)
        }
    }

    val colors = LocalAppColors.current
    val context = LocalContext.current
        val query by vm.query.collectAsState()
        val patients by vm.patients.collectAsState()
        val currentTab by vm.currentTabChip.collectAsState()
        val specScope by vm.specialistScope.collectAsState()

        var showFiltersMenu by remember { mutableStateOf(false) }
        var patientToArchive by remember { mutableStateOf<PatientEntity?>(null) }

        val isSpecialist = userProfile?.role == UserRole.SPECIALIST
        val isOwner = userProfile?.role == UserRole.OWNER

        AoScreenContainer {
            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(text = L.patients, style = AoTitleStyle, fontWeight = FontWeight.Bold, color = colors.text)
                        Text(text = "${patients.size} ${L.patients_count}", style = AoCaptionStyle, color = colors.textMuted)
                    }
                    AoButton(
                        text = "+ ${L.add}",
                        onClick = onAdd,
                        style = AoButtonStyle.Primary,
                        modifier = Modifier.height(40.dp)
                    )
                }

                // Search Field
                AoTextField(
                    placeholder = L.search_patient,
                    value = query,
                    onValueChange = { vm.setQuery(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    leadingIcon = { Icon(Icons.Rounded.Search, null, tint = colors.textMuted) }
                )

                // Specialist My Patients / All Clinic toggle
                if (isSpecialist) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = specScope == SpecialistScope.MY_PATIENTS,
                            onClick = { vm.setSpecialistScope(SpecialistScope.MY_PATIENTS) },
                            label = { Text("My Patients") }
                        )
                        FilterChip(
                            selected = specScope == SpecialistScope.ALL_CLINIC,
                            onClick = { vm.setSpecialistScope(SpecialistScope.ALL_CLINIC) },
                            label = { Text("All Clinic") }
                        )
                    }
                }

                // Filter Chips Row: exactly 4 visible (All, With Balance, New, Children) + Filters button
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val chips = listOf(
                        PatientTabChip.ALL to L.filter_all,
                        PatientTabChip.BALANCE to L.filter_balance,
                        PatientTabChip.NEW to L.filter_new,
                        PatientTabChip.CHILDREN to L.filter_children
                    )
                    chips.forEach { (chip, label) ->
                        val isSelected = currentTab == chip
                        AoPill(
                            text = label,
                            tone = if (isSelected) AoPillTone.Info else AoPillTone.Neutral,
                            modifier = Modifier.clickable { vm.setTabChip(chip) }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    Box {
                        IconButton(onClick = { showFiltersMenu = true }) {
                            Icon(Icons.Rounded.FilterList, contentDescription = L.filters_button, tint = colors.primary)
                        }
                        DropdownMenu(
                            expanded = showFiltersMenu,
                            onDismissRequest = { showFiltersMenu = false },
                            containerColor = AoTheme.colors.surface,
                            shape = AoTheme.shapes.card
                        ) {
                            PatientFilter.entries
                                .filter { it != PatientFilter.ALL && it != PatientFilter.WITH_DEBT }
                                .forEach { filter ->
                                    DropdownMenuItem(
                                        text = { Text(if (isArabic) filter.labelAr else filter.label) },
                                        onClick = {
                                            vm.setExtraFilter(filter)
                                            showFiltersMenu = false
                                        }
                                    )
                                }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(L.archived_patients) },
                                onClick = {
                                    showFiltersMenu = false
                                    onNavigate(Routes.ARCHIVED_PATIENTS)
                                }
                            )
                        }
                    }
                }

                // Patients List
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (patients.isEmpty()) {
                        item {
                            if (query.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Text(
                                        text = L.no_search_v3,
                                        style = AoBodyStyle,
                                        color = colors.textMuted
                                    )
                                    AoButton(
                                        text = "+ ${L.add}",
                                        onClick = onAdd,
                                        style = AoButtonStyle.Primary
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(16.dp)
                                ) {
                                    Text(
                                        text = L.empty_patients_v3,
                                        style = AoBodyStyle,
                                        color = colors.textMuted
                                    )
                                    AoButton(
                                        text = "+ ${L.add}",
                                        onClick = onAdd,
                                        style = AoButtonStyle.Primary
                                    )
                                }
                            }
                        }
                    } else {
                        items(patients, key = { it.patient.id }) { model ->
                            val patient = model.patient
                            var showLongPressMenu by remember { mutableStateOf(false) }

                            val hideMoney = isSpecialist && patient.assignedDoctorId.isNotBlank() && patient.assignedDoctorId != userProfile?.uid

                            Box {
                                AoCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = { onOpenPatient(patient.id) },
                                            onLongClick = { showLongPressMenu = true }
                                        )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            PatientAvatar(
                                                gender = genderFromStored(patient.gender),
                                                ageYears = patient.age,
                                                size = 48.dp
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = patient.name,
                                                    style = AoSectionStyle,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.text,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${patient.age}y · ${patient.phone} • #${patient.id.takeLast(6)}",
                                                    style = AoCaptionStyle,
                                                    color = colors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }

                                        if (!hideMoney) {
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
                                            val badgeColor = when {
                                                model.totalDebt > 0.1 -> colors.danger
                                                model.walletBalance > 0.1 -> colors.primary
                                                else -> colors.textMuted
                                            }

                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "${amount.toInt()}",
                                                    style = AoSectionStyle,
                                                    fontWeight = FontWeight.Bold,
                                                    color = badgeColor
                                                )
                                                Text(
                                                    text = label,
                                                    style = AoCaptionStyle,
                                                    color = badgeColor
                                                )
                                            }
                                        }
                                    }
                                }

                                DropdownMenu(
                                    expanded = showLongPressMenu,
                                    onDismissRequest = { showLongPressMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(L.call) },
                                        onClick = {
                                            showLongPressMenu = false
                                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${patient.phone}"))
                                            context.startActivity(intent)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(L.whatsapp) },
                                        onClick = {
                                            showLongPressMenu = false
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://api.whatsapp.com/send?phone=${patient.phone}"))
                                            context.startActivity(intent)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(L.new_appointment) },
                                        onClick = {
                                            showLongPressMenu = false
                                            onNavigate(Routes.APPOINTMENT_HUB)
                                        }
                                    )
                                    if (isOwner) {
                                        DropdownMenuItem(
                                            text = { Text(L.archive, color = colors.danger) },
                                            onClick = {
                                                showLongPressMenu = false
                                                patientToArchive = patient
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        patientToArchive?.let { patient ->
            AlertDialog(
                onDismissRequest = { patientToArchive = null },
                containerColor = LocalAppColors.current.surface,
                title = { Text(L.archive) },
                text = { Text(L.archive_confirm) },
                confirmButton = {
                    TextButton(onClick = {
                        vm.archivePatient(patient.id) {
                            patientToArchive = null
                        }
                    }) {
                        Text(L.confirm, color = colors.danger)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { patientToArchive = null }) {
                        Text(L.cancel)
                    }
                }
            )
        }
}
