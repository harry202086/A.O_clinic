package com.aoclinic.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.AuthManager
import com.aoclinic.system.Capability
import com.aoclinic.system.SessionManager
import com.aoclinic.system.UserRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.text.SimpleDateFormat
import java.util.*
import javax.inject.Inject

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class ClinicalAnalyticsVm @Inject constructor(
    private val db: AppDatabase,
    private val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy
) : ViewModel() {

    private val _timeRange = MutableStateFlow(StatisticsTimeRange.MONTH)
    val timeRange: StateFlow<StatisticsTimeRange> = _timeRange.asStateFlow()

    private val _customDateRange = MutableStateFlow<Pair<Long, Long>?>(null)
    val startDate = _customDateRange.map { it?.first }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val endDate = _customDateRange.map { it?.second }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val userProfile = authManager.userProfile

    val canViewAnalytics: StateFlow<Boolean> = sessionManager.session.map {
        accessPolicy.can(Capability.CLINICAL_ANALYTICS_VIEW, it)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val snapshot: StateFlow<ClinicalAnalyticsSnapshot> = combine(
        _timeRange,
        _customDateRange,
        userProfile.map { it?.clinicId ?: "" }.distinctUntilChanged()
    ) { range, custom, cid ->
        Pair(Pair(range, custom), cid)
    }.flatMapLatest { (rangeAndCustom, cid) ->
        val rangeVal = rangeAndCustom.first
        val customVal = rangeAndCustom.second
        if (cid.isBlank()) {
            return@flatMapLatest flowOf(ClinicalAnalyticsSnapshot())
        }
        val (since, until) = computePeriodRange(rangeVal, customVal)

        // Fully reactive targeted Room DAO queries (no broad full-clinic in-memory filtering)
        db.patientDao().countTotalPatientsFlow(cid)
            .combine(db.patientDao().countNewPatients(cid, since, until)) { totalP, newP -> Pair(totalP, newP) }
            .combine(db.visitDao().countEncountersFlow(cid, since, until)) { pair, enc -> Triple(pair.first, pair.second, enc) }
            .combine(db.visitDao().countActivePatientsFlow(cid, since, until)) { triple, activeP -> Quad(triple.first, triple.second, triple.third, activeP) }
            .combine(db.visitDao().countReturningPatientsFlow(cid, since, until)) { quad, returningP -> Quint(quad.first, quad.second, quad.third, quad.fourth, returningP) }
            .combine(db.toothRecordDao().getProcedureStats(cid, since, until)) { quint, procStats -> Hex(quint.first, quint.second, quint.third, quint.fourth, quint.fifth, procStats) }
            .combine(db.toothRecordDao().getProceduresByToothFlow(cid, since, until)) { hex, toothStats -> Pair(hex, toothStats) }
            .combine(db.toothRecordDao().getPatientToothActivityForPeriodFlow(cid, since, until)) { pair, toothActivity -> Pair(pair, toothActivity) }
            .combine(db.visitDao().getVisitsForPeriodFlow(cid, since, until)) { pair, periodVisits -> Pair(pair, periodVisits) }
            .combine(db.toothRecordDao().getProceduresForPeriodFlow(cid, since, until)) { pair, periodProcedures -> Pair(pair, periodProcedures) }
            .combine(db.treatmentCaseDao().getCasesForPeriodFlow(cid, since, until)) { pair, periodCases -> Pair(pair, periodCases) }
            .combine(db.treatmentRecommendationDao().getRecommendationsForPeriodFlow(cid, since, until)) { pair, periodRecs -> Pair(pair, periodRecs) }
            .combine(db.labOrderDao().allFlowForClinic(cid)) { pair, rawLabOrders: List<LabOrderEntity> ->
                val session = sessionManager.session.value
                val canSeeCost = session.role == UserRole.OWNER || session.role == UserRole.SPECIALIST
                val labOrders = if (canSeeCost) rawLabOrders else rawLabOrders.map { it.copy(cost = null, costPiastres = null, paidAt = null) }
                val periodRecs = pair.second
                val periodCases = pair.first.second
                val periodProcedures = pair.first.first.second
                val periodVisits = pair.first.first.first.second
                val toothActivity = pair.first.first.first.first.second
                val toothStats = pair.first.first.first.first.first.second
                val hex = pair.first.first.first.first.first.first
                val totalP = hex.first
                val newP = hex.second
                val encounters = hex.third
                val activeP = hex.fourth
                val returningP = hex.fifth
                val procStats = hex.sixth

                val totalProcedures = periodProcedures.size
                val proceduresPerEncounter = if (encounters > 0) totalProcedures.toFloat() / encounters else 0f
                val encountersPerPatient = if (activeP > 0) encounters.toFloat() / activeP else 0f

                // Procedure Counts & Top Procedures
                val totalProcCount = totalProcedures.coerceAtLeast(1)
                val topProcedures = procStats.map { stat ->
                    ProcedureStat(
                        name = stat.name.lowercase().replace("_", " ").replaceFirstChar { c -> if (c.isLowerCase()) c.titlecase(Locale.ROOT) else c.toString() },
                        count = stat.count,
                        totalRevenue = stat.totalRevenue,
                        percentage = (stat.count.toFloat() / totalProcCount)
                    )
                }.sortedByDescending { it.count }.take(5)

                // Tooth Analytics & Activity-Based Dentition Classification
                val proceduresByToothMap = toothStats.associate { it.toothNumber.toString() to it.count }
                val primaryPatientIds = toothActivity.filter { it.toothNumber in 51..85 }.map { it.patientId }.toSet()
                val permanentPatientIds = toothActivity.filter { it.toothNumber in 11..48 }.map { it.patientId }.toSet()

                val primaryCount = primaryPatientIds.size
                val permanentCount = permanentPatientIds.size
                val mixedCount = primaryPatientIds.intersect(permanentPatientIds).size

                // Treatment Cases (Period Activity & Scope via Canonical TreatmentCaseScope.parse)
                val activeCases = periodCases.count { !it.isDeleted && it.status == TreatmentCaseStatus.IN_PROGRESS }
                val completedCases = periodCases.count { !it.isDeleted && it.status == TreatmentCaseStatus.COMPLETED }
                val abandonedCases = periodCases.count { !it.isDeleted && it.status == TreatmentCaseStatus.ABANDONED }

                val scopeMap = mutableMapOf<String, Int>()
                periodCases.filter { !it.isDeleted }.forEach { c ->
                    val scopeObj = TreatmentCaseScope.parse(c.toothNumber, c.targetTeethJson)
                    val scopeName = when (scopeObj) {
                        is TreatmentCaseScope.FullMouth -> "Full Mouth"
                        is TreatmentCaseScope.MultiTooth -> "Multi-Tooth"
                        is TreatmentCaseScope.SingleTooth -> "Single Tooth"
                        is TreatmentCaseScope.General -> "General"
                    }
                    scopeMap[scopeName] = (scopeMap[scopeName] ?: 0) + 1
                }

                val casesByClassMap = periodCases.filter { !it.isDeleted }.groupBy { it.procedureType.name }
                    .mapValues { (_, cList) -> cList.size }

                // Recommendations
                val activeRecs = periodRecs.filter { !it.isDeleted }
                val recommendationLifecycleMap = activeRecs.groupBy { it.status.name }
                    .mapValues { (_, rList) -> rList.size }

                // Lab Orders
                val periodLabs = labOrders.filter { !it.isDeleted && it.sentDate >= since && it.sentDate < until }
                val labSent = periodLabs.size
                val labDelivered = periodLabs.count { it.status.equals("DELIVERED", ignoreCase = true) }
                val labReturned = periodLabs.count { it.status.equals("RETURNED_TO_LAB", ignoreCase = true) }

                // Dynamic Date Bucket Formatting
                val dfBucket = when(rangeVal) {
                    StatisticsTimeRange.DAY, StatisticsTimeRange.WEEK -> SimpleDateFormat("dd/MM", Locale.ENGLISH)
                    StatisticsTimeRange.MONTH -> SimpleDateFormat("dd/MM", Locale.ENGLISH)
                    StatisticsTimeRange.YEAR -> SimpleDateFormat("MMM", Locale.ENGLISH)
                }
                val calendar = Calendar.getInstance()

                // ALL 5 TIME-BUCKETED TRENDS
                val patientActivityTrend = periodVisits.groupBy { 
                    calendar.timeInMillis = it.visitDate
                    dfBucket.format(calendar.time)
                }.map { (bucket, list) -> bucket to list.map { it.patientId }.distinct().size.toDouble() }.sortedBy { it.first }

                val clinicalTrend = periodVisits.groupBy { 
                    calendar.timeInMillis = it.visitDate
                    dfBucket.format(calendar.time)
                }.map { (bucket, list) -> bucket to list.size.toDouble() }.sortedBy { it.first }

                val procedureTrend = periodProcedures.groupBy { 
                    calendar.timeInMillis = it.creationTimestamp
                    dfBucket.format(calendar.time)
                }.map { (bucket, list) -> bucket to list.size.toDouble() }.sortedBy { it.first }

                val caseTrend = periodCases.groupBy { 
                    calendar.timeInMillis = it.startedAt
                    dfBucket.format(calendar.time)
                }.map { (bucket, list) -> bucket to list.size.toDouble() }.sortedBy { it.first }

                val recTrend = periodRecs.groupBy { 
                    calendar.timeInMillis = it.recommendedAt
                    dfBucket.format(calendar.time)
                }.map { (bucket, list) -> bucket to list.size.toDouble() }.sortedBy { it.first }

                ClinicalAnalyticsSnapshot(
                    isLoading = false,
                    timeRange = rangeVal,
                    totalPatients = totalP,
                    newPatients = newP,
                    returningPatients = returningP,
                    activePatients = activeP,
                    encounters = encounters,
                    proceduresPerformed = totalProcedures,
                    proceduresPerEncounter = proceduresPerEncounter,
                    encountersPerPatient = encountersPerPatient,
                    procedureCounts = procStats.associate { it.name to it.count },
                    topClinicalProcedures = topProcedures,
                    proceduresByTooth = proceduresByToothMap,
                    primaryDentitionCount = primaryCount,
                    mixedDentitionCount = mixedCount,
                    permanentDentitionCount = permanentCount,
                    activeCases = activeCases,
                    completedCases = completedCases,
                    abandonedCases = abandonedCases,
                    casesByScope = scopeMap,
                    casesByClassification = casesByClassMap,
                    recommendationsCount = activeRecs.size,
                    recommendationLifecycle = recommendationLifecycleMap,
                    linkedLabOrders = periodLabs.size,
                    labSent = labSent,
                    labDelivered = labDelivered,
                    labReturned = labReturned,
                    labRemakes = labReturned,
                    patientActivityTrendBuckets = patientActivityTrend,
                    clinicalTrendBuckets = clinicalTrend,
                    procedureTrendBuckets = procedureTrend,
                    caseTrendBuckets = caseTrend,
                    recommendationTrendBuckets = recTrend
                )
            }
    }.flowOn(Dispatchers.Default)
     .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ClinicalAnalyticsSnapshot(isLoading = true))

    private fun computePeriodRange(range: StatisticsTimeRange, custom: Pair<Long, Long>?): Pair<Long, Long> {
        if (custom != null) return custom
        val since = when(range) {
            StatisticsTimeRange.DAY -> getStartOfToday()
            StatisticsTimeRange.WEEK -> getStartOfWeek()
            StatisticsTimeRange.MONTH -> getStartOfMonth()
            StatisticsTimeRange.YEAR -> getStartOfYear()
        }
        val until = System.currentTimeMillis()
        return since to until
    }

    private fun getStartOfToday() = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun getStartOfWeek() = Calendar.getInstance().apply {
        timeInMillis = getStartOfToday()
        set(Calendar.DAY_OF_WEEK, firstDayOfWeek)
    }.timeInMillis

    private fun getStartOfMonth() = Calendar.getInstance().apply {
        timeInMillis = getStartOfToday()
        set(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis

    private fun getStartOfYear() = Calendar.getInstance().apply {
        timeInMillis = getStartOfToday()
        set(Calendar.DAY_OF_YEAR, 1)
    }.timeInMillis

    fun setRange(range: StatisticsTimeRange) {
        _timeRange.value = range
        _customDateRange.value = null
    }

    fun setCustomRange(start: Long, end: Long) {
        _customDateRange.value = start to end
    }

    fun moveToPreviousPeriod() {
        val (since, until) = computePeriodRange(_timeRange.value, _customDateRange.value)
        val delta = until - since
        _customDateRange.value = (since - delta) to since
    }

    fun moveToNextPeriod() {
        val (since, until) = computePeriodRange(_timeRange.value, _customDateRange.value)
        val delta = until - since
        _customDateRange.value = until to (until + delta)
    }
}
