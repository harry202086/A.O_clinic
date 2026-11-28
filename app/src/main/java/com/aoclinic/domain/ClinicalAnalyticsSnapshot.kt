package com.aoclinic.domain

data class ClinicalAnalyticsSnapshot(
    val isLoading: Boolean = false,
    val error: String? = null,
    val timeRange: StatisticsTimeRange = StatisticsTimeRange.MONTH,
    // Patient Activity
    val totalPatients: Int = 0,
    val newPatients: Int = 0,
    val returningPatients: Int = 0,
    val activePatients: Int = 0,
    // Clinical Activity
    val encounters: Int = 0,
    val proceduresPerformed: Int = 0,
    val proceduresPerEncounter: Float = 0f,
    val encountersPerPatient: Float = 0f,
    // Procedure Analytics
    val procedureCounts: Map<String, Int> = emptyMap(),
    val topClinicalProcedures: List<ProcedureStat> = emptyList(),
    // Tooth Analytics
    val proceduresByTooth: Map<String, Int> = emptyMap(),
    val primaryDentitionCount: Int = 0,
    val mixedDentitionCount: Int = 0,
    val permanentDentitionCount: Int = 0,
    // Treatment Case Analytics
    val activeCases: Int = 0,
    val completedCases: Int = 0,
    val abandonedCases: Int = 0,
    val casesByScope: Map<String, Int> = emptyMap(),
    val casesByClassification: Map<String, Int> = emptyMap(),
    // Recommendation Analytics
    val recommendationsCount: Int = 0,
    val recommendationLifecycle: Map<String, Int> = emptyMap(),
    // Lab Analytics
    val linkedLabOrders: Int = 0,
    val labSent: Int = 0,
    val labDelivered: Int = 0,
    val labReturned: Int = 0,
    val labRemakes: Int = 0,
    // ALL 5 REQUIRED TIME-BUCKETED TRENDS
    val patientActivityTrendBuckets: List<Pair<String, Double>> = emptyList(),
    val clinicalTrendBuckets: List<Pair<String, Double>> = emptyList(),
    val procedureTrendBuckets: List<Pair<String, Double>> = emptyList(),
    val caseTrendBuckets: List<Pair<String, Double>> = emptyList(),
    val recommendationTrendBuckets: List<Pair<String, Double>> = emptyList()
)
