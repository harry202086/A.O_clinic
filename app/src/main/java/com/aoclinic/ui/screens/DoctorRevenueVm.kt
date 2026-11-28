package com.aoclinic.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.domain.*
import com.aoclinic.system.AuthManager
import com.aoclinic.system.UserProfile
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.*
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import javax.inject.Inject

data class ClinicianDailyActivity(
    val date: String,
    val dateMillis: Long,
    val casesCount: Int
)

@Serializable
data class ClinicianCaseActivity(
    val patientName: String,
    val procedureName: String,
    val status: String,
    val toothNumber: Int,
    val dateMillis: Long
)

@HiltViewModel
class DoctorRevenueVm @Inject constructor(
    private val clinicalRepo: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val authManager: AuthManager,
    savedStateHandle: SavedStateHandle
) : ViewModel() {
    val doctorUid: String = savedStateHandle.get<String>("doctorUid") ?: ""
    private val df = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)

    val userProfile: StateFlow<UserProfile?> = authManager.userProfile
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _selectedDateMillis = MutableStateFlow<Long?>(null)
    val selectedDateMillis = _selectedDateMillis.asStateFlow()

    private val _selectedMonth = MutableStateFlow(Calendar.getInstance())
    val selectedMonth = _selectedMonth.asStateFlow()

    private val _staffList = MutableStateFlow<List<UserProfile>>(emptyList())
    val doctorProfile = _staffList.map { list -> list.find { it.uid == doctorUid } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        userProfile.filterNotNull().onEach { profile ->
            _staffList.value = authManager.getClinicStaff(profile.clinicId)
        }.launchIn(viewModelScope)
    }

    private data class ClinicianActivityBaseData(
        val visits: List<VisitEntity>,
        val records: List<ToothRecordEntity>,
        val doctor: UserProfile
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val baseActivityData: Flow<ClinicianActivityBaseData> = combine(
        clinicalRepo.allVisitsFlow(),
        toothRecordRepo.allToothRecordsFlow(),
        doctorProfile.filterNotNull()
    ) { visits, records, doctor ->
        ClinicianActivityBaseData(visits, records, doctor)
    }.shareIn(viewModelScope, SharingStarted.WhileSubscribed(5000), replay = 1)

    val dailyRevenues: StateFlow<List<ClinicianDailyActivity>> = combine(
        baseActivityData,
        _selectedMonth.filterNotNull()
    ) { base, monthCal ->
        val records = base.records
        val activities = mutableMapOf<String, Pair<Long, Int>>()

        val targetMonth = monthCal.get(Calendar.MONTH)
        val targetYear = monthCal.get(Calendar.YEAR)

        records.forEach { record ->
            if (record.doctorId == doctorUid && !record.isDeleted) {
                val recordTime = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
                val sCal = Calendar.getInstance().apply { timeInMillis = recordTime }
                if (sCal.get(Calendar.MONTH) == targetMonth && sCal.get(Calendar.YEAR) == targetYear) {
                    val dateKey = df.format(Date(recordTime))
                    val currentCount = activities[dateKey]?.second ?: 0
                    activities[dateKey] = recordTime to (currentCount + 1)
                }
            }
        }

        activities.map { (date, data) ->
            ClinicianDailyActivity(date, data.first, data.second)
        }.sortedByDescending { it.dateMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val caseDetails: StateFlow<List<ClinicianCaseActivity>> = combine(
        baseActivityData,
        _selectedDateMillis
    ) { base, selectedDate ->
        val visits = base.visits
        val records = base.records

        if (selectedDate == null) return@combine emptyList<ClinicianCaseActivity>()

        val cal = Calendar.getInstance().apply { timeInMillis = selectedDate }
        val targetDay = cal.get(Calendar.DAY_OF_YEAR)
        val targetYear = cal.get(Calendar.YEAR)

        val vMap = visits.associateBy { it.id }
        val list = mutableListOf<ClinicianCaseActivity>()

        records.forEach { record ->
            if (record.doctorId == doctorUid && !record.isDeleted) {
                val recordTime = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
                val sCal = Calendar.getInstance().apply { timeInMillis = recordTime }
                if (sCal.get(Calendar.DAY_OF_YEAR) == targetDay && sCal.get(Calendar.YEAR) == targetYear) {
                    val visit = vMap[record.visitId]
                    val patientName = visit?.patientName?.ifBlank { "Patient" } ?: "Unknown"
                    val procedureName = record.procedureType.name
                    list.add(ClinicianCaseActivity(patientName, procedureName, record.status.name, record.toothNumber, recordTime))
                }
            }
        }
        list.sortedByDescending { it.dateMillis }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectDate(millis: Long?) {
        _selectedDateMillis.value = millis
    }

    fun setMonth(month: Int, year: Int) {
        _selectedMonth.value = Calendar.getInstance().apply {
            set(Calendar.MONTH, month)
            set(Calendar.YEAR, year)
        }
    }
}
