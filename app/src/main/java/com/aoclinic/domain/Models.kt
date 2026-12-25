package com.aoclinic.domain

import com.aoclinic.data.db.PatientEntity
import com.aoclinic.data.db.VisitEntity
import com.aoclinic.data.db.LabOrderEntity
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.data.db.AppointmentEntity
import com.aoclinic.data.db.ClinicalFactEntity
import com.aoclinic.data.db.TransactionSource
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json

@Serializable
enum class ProcedureType { 
    @SerialName("FILLING") FILLING, 
    @SerialName("RCT") RCT, 
    @SerialName("EXTRACTION") EXTRACTION, 
    @SerialName("PULPOTOMY") PULPOTOMY, 
    @SerialName("PULPECTOMY") PULPECTOMY, 
    @SerialName("SCALING") SCALING, 
    @SerialName("CROWN") CROWN, 
    @SerialName("BRIDGE") BRIDGE, 
    @SerialName("RPD") RPD, 
    @SerialName("COMPLETE_DENTURE") COMPLETE_DENTURE,
    @SerialName("ENDO_REtreatment") ENDO_REtreatment, 
    @SerialName("FOLLOW_UP") FOLLOW_UP, 
    @SerialName("VENEER") VENEER, 
    @SerialName("BLEACHING") BLEACHING, 
    @SerialName("GINGIVECTOMY") GINGIVECTOMY, 
    @SerialName("DEEP_SCALING") DEEP_SCALING, 
    @SerialName("IMPACTED_SURGERY") IMPACTED_SURGERY, 
    @SerialName("ABSESS_DRAINAGE") ABSESS_DRAINAGE, 
    @SerialName("FLUORIDE") FLUORIDE, 
    @SerialName("SEALANT") SEALANT, 
    @SerialName("RECEMENTATION") RECEMENTATION, 
    @SerialName("SPLINTING") SPLINTING, 
    @SerialName("NIGHT_GUARD") NIGHT_GUARD,
    @SerialName("APEXIFICATION") APEXIFICATION, 
    @SerialName("VITAL_PULP_THERAPY") VITAL_PULP_THERAPY, 
    @SerialName("REVASCULARIZATION") REVASCULARIZATION,
    @SerialName("PEDO_GEN") PEDO_GEN,
    @SerialName("INLAY") INLAY, 
    @SerialName("ONLAY") ONLAY, 
    @SerialName("OVERLAY") OVERLAY, 
    @SerialName("ENDOCROWN") ENDOCROWN,
    @SerialName("PERIODONTAL_CHART") PERIODONTAL_CHART,
    @SerialName("CARIES") CARIES,
    @SerialName("MISSING") MISSING,
    @SerialName("EXISTING_RESTO") EXISTING_RESTO,
    @SerialName("EXISTING_PROSTHO") EXISTING_PROSTHO,
    @SerialName("BIOPSY") BIOPSY,
    @SerialName("ORAL_LESION_DX") ORAL_LESION_DX,
    @SerialName("TMJ_THERAPY") TMJ_THERAPY,
    @SerialName("JAW_FRACTURE_FIX") JAW_FRACTURE_FIX,
    @SerialName("HOSPITAL_REFERRAL") HOSPITAL_REFERRAL,
    @SerialName("BITE_RAISING") BITE_RAISING,
    @SerialName("OCCLUSAL_SPLINT") OCCLUSAL_SPLINT,
    @SerialName("SPACE_MAINTAINER") SPACE_MAINTAINER,
    @SerialName("BONE_GRAFT") BONE_GRAFT,
    @SerialName("INTACT") INTACT,
    @SerialName("FRACTURED") FRACTURED,
    @SerialName("GUM_GRAFT") GUM_GRAFT,
    @SerialName("DRUG_PRESCRIPTION") DRUG_PRESCRIPTION,
    @SerialName("IMPLANT_PLACEMENT") IMPLANT_PLACEMENT,
    @SerialName("IMPLANT_RESTORATION") IMPLANT_RESTORATION,
    @SerialName("SINUS_LIFT") SINUS_LIFT,
    @SerialName("PERIODONTAL_POCKET") PERIODONTAL_POCKET,
    @SerialName("PERIAPICAL_LESION") PERIAPICAL_LESION,
    @SerialName("TOOTH_WEAR") TOOTH_WEAR,
    @SerialName("OTHER") OTHER
}

object ProcedureTypeCatalog {
    val notOfferedTypes: Set<ProcedureType> = setOf(
        ProcedureType.FOLLOW_UP, ProcedureType.PERIODONTAL_CHART, ProcedureType.CARIES,
        ProcedureType.MISSING, ProcedureType.EXISTING_RESTO, ProcedureType.EXISTING_PROSTHO,
        ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX, ProcedureType.TMJ_THERAPY,
        ProcedureType.HOSPITAL_REFERRAL, ProcedureType.OCCLUSAL_SPLINT, ProcedureType.BONE_GRAFT,
        ProcedureType.INTACT, ProcedureType.FRACTURED, ProcedureType.GUM_GRAFT,
        ProcedureType.DRUG_PRESCRIPTION, ProcedureType.PERIODONTAL_POCKET,
        ProcedureType.PERIAPICAL_LESION, ProcedureType.TOOTH_WEAR, ProcedureType.OTHER
    )
    val offeredTypes: List<ProcedureType> = ProcedureType.entries.filter { it !in notOfferedTypes }
}

val ProcedureType.defaultPrice: Double
    get() = when (this) {
        ProcedureType.FILLING -> 50.0
        ProcedureType.RCT -> 150.0
        ProcedureType.EXTRACTION -> 40.0
        ProcedureType.SCALING -> 30.0
        ProcedureType.CROWN -> 200.0
        ProcedureType.PULPOTOMY -> 60.0
        ProcedureType.PULPECTOMY -> 80.0
        ProcedureType.VENEER -> 250.0
        ProcedureType.BLEACHING -> 100.0
        ProcedureType.IMPACTED_SURGERY -> 120.0
        else -> 0.0
    }

@Serializable
enum class RecordStatus { ACTIVE, COMPLETED, PROPOSED, EXISTING, CANCELLED }

@Serializable
enum class TreatmentRecommendationStatus {
    @SerialName("RECOMMENDED") RECOMMENDED,
    @SerialName("ACCEPTED") ACCEPTED,
    @SerialName("DEFERRED") DEFERRED,
    @SerialName("DECLINED") DECLINED
}

@Serializable
enum class TreatmentCaseStatus {
    @SerialName("IN_PROGRESS") IN_PROGRESS,
    @SerialName("COMPLETED") COMPLETED,
    @SerialName("ABANDONED") ABANDONED
}

@Serializable
enum class EncounterStatus {
    @SerialName("OPEN") OPEN,
    @SerialName("COMPLETED") COMPLETED,
    @SerialName("CANCELLED") CANCELLED,
    @SerialName("UNKNOWN") UNKNOWN
}

sealed class TreatmentCaseScope {
    data class SingleTooth(val toothNumber: Int) : TreatmentCaseScope()
    data class MultiTooth(val teeth: Set<Int>) : TreatmentCaseScope()
    object FullMouth : TreatmentCaseScope()
    object General : TreatmentCaseScope()

    companion object {
        fun parse(toothNumber: Int?, targetTeethJson: String?): TreatmentCaseScope {
            if (targetTeethJson == "FULL_MOUTH") {
                if (toothNumber != null) {
                    throw IllegalArgumentException("Contradictory scope: toothNumber ($toothNumber) cannot be set when targetTeethJson is FULL_MOUTH")
                }
                return FullMouth
            }
            if (!targetTeethJson.isNullOrBlank()) {
                val list = try {
                    Json.decodeFromString<List<Int>>(targetTeethJson)
                } catch (e: Exception) {
                    throw IllegalArgumentException("Malformed targetTeethJson scope: $targetTeethJson", e)
                }
                if (list.isEmpty()) {
                    throw IllegalArgumentException("Invalid empty targetTeethJson scope: []")
                }
                return MultiTooth(list.toSet())
            }
            if (toothNumber != null) return SingleTooth(toothNumber)
            return General
        }
    }
}

@Serializable
enum class ClinicalLifecycle {
    CREATED,
    ACTIVE,
    IN_PROGRESS,
    COMPLETED,
    CLOSED,
    REOPENED
}

@Serializable
enum class ClinicalEventType {
    @SerialName("CARIES_DETECTED") CARIES_DETECTED,
    @SerialName("PAIN_REPORTED") PAIN_REPORTED,
    @SerialName("ACCESS_OPENED") ACCESS_OPENED,
    @SerialName("WORKING_LENGTH_DONE") WORKING_LENGTH_DONE,
    @SerialName("IRRIGATION_DONE") IRRIGATION_DONE,
    @SerialName("MEDICATION_PLACED") MEDICATION_PLACED,
    @SerialName("OBTURATION_COMPLETED") OBTURATION_COMPLETED,
    @SerialName("EXTRACTION_COMPLETED") EXTRACTION_COMPLETED,
    @SerialName("TEMP_CROWN_PLACED") TEMP_CROWN_PLACED,
    @SerialName("FINAL_CROWN_DELIVERED") FINAL_CROWN_DELIVERED,
    @SerialName("XRAY_CAPTURED") XRAY_CAPTURED,
    @SerialName("PROCEDURE_COMPLETED") PROCEDURE_COMPLETED,
    @SerialName("OBJECTIVE_COMPLETED") OBJECTIVE_COMPLETED,
    @SerialName("PROCEDURE_REOPENED") PROCEDURE_REOPENED,
    @SerialName("OBJECTIVE_REOPENED") OBJECTIVE_REOPENED,
    @SerialName("PROCEDURE_INITIATED") PROCEDURE_INITIATED,
    @SerialName("STABILIZATION_REACHED") STABILIZATION_REACHED,
    @SerialName("HEALING_PHASE_STARTED") HEALING_PHASE_STARTED,
    @SerialName("FOLLOW_UP_LOGGED") FOLLOW_UP_LOGGED,
    @SerialName("CONSULTATION_DONE") CONSULTATION_DONE,
    @SerialName("LAB_ORDER_SENT") LAB_ORDER_SENT
}

@Serializable
enum class SpecialtyType {
    ENDODONTICS, RESTORATIVE, PROSTHODONTICS, ORAL_SURGERY, PERIODONTICS, 
    IMPLANTOLOGY, ORTHODONTICS, EMERGENCY, PEDIATRIC, REFERRAL, GENERAL
}

@Serializable
data class CanonicalChronology(
    val eventId: String,
    val deviceId: String,
    val logicalClock: Long,
    val procedureId: String? = null,
    val objectiveId: String? = null,
    val specialtyType: SpecialtyType = SpecialtyType.GENERAL,
    val createdAt: Long,
    val ingestionSequence: Long,
    val replaySequence: Long
)

@Serializable
data class ClinicalProcedureEvent(
    val id: String,
    val patientId: String,
    val objectiveId: String?,
    val toothNumber: Int?,
    val procedureType: ProcedureType?,
    val eventType: ClinicalEventType,
    val lifecycle: ClinicalLifecycle,
    val timestamp: Long,
    val metadata: Map<String, String> = emptyMap(),
    val chronology: CanonicalChronology? = null
)

@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.FIELD)
annotation class LegacyReadPath

@Serializable
enum class RecoveryOperationType {
    REPLAY_REBUILD, PROJECTION_REGEN, HISTORICAL_MIGRATION, 
    SYNC_CONVERGENCE, ALLOCATION_FIX, BOOTSTRAP_HYDRATION
}

@Serializable
enum class RecoveryStatus { STABLE, RECOVERING, QUARANTINED, REBUILDING, FAILED }

@Serializable
enum class RecoveryPriority { CRITICAL_IMMEDIATE, HIGH_BACKGROUND, FULL_AUDIT }

interface CompensatingAction { fun undo() }

@Serializable
enum class PlanType { CASH, INSTALLMENT, DEFERRED, PARTIAL, MIXED }

@Serializable
enum class InstallmentStatus { ACTIVE, PAID_IN_FULL, OVERDUE, CANCELLED }

@Serializable
enum class InstallmentEntryStatus { PENDING, PAID, PARTIALLY_PAID, MISSED }

@Serializable
data class InstallmentEntry(
    val sequenceNumber: Int,
    val dueDate: Long,
    val amount: Double,
    val paidAmount: Double = 0.0,
    val status: InstallmentEntryStatus = InstallmentEntryStatus.PENDING
)

@Serializable
data class InstallmentPlan(
    val id: String,
    val patientId: String,
    val createdAt: Long,
    val totalAmount: Double,
    val remainingAmount: Double,
    val installmentCount: Int,
    val status: InstallmentStatus,
    val schedule: List<InstallmentEntry>,
    val financialDigest: String
)



@Serializable
data class DebtPriority(
    val targetId: String,
    val targetType: String,
    val amount: Double,
    val ageDays: Int,
    val priorityScore: Double,
    val reason: String
)

@Serializable
data class FinancialRecommendationExplanation(
    val title: String,
    val details: List<String>,
    val derivedFrom: List<String>
)

@Serializable
data class PatientFinancialScore(
    val patientId: String,
    val calculatedAt: Long,
    val reliabilityScore: Double,
    val overdueRiskScore: Double,
    val collectionPriorityScore: Double,
    val installmentCapacityScore: Double,
    val financialStabilityIndex: Double,
    val riskScore: Double = 0.0,
    val complianceScore: Double = 0.0,
    val paymentReliabilityIndex: Double = 0.0,
    val deterministicDigest: String
)

@Serializable
enum class FinancialHealthStatus {
    STABLE,
    WATCHLIST,
    HIGH_RISK,
    CRITICAL
}

@Serializable
data class FinancialHealthIndex(
    val patientId: String,
    val status: FinancialHealthStatus,
    val indicators: List<String>,
    val generatedAt: Long
)

@Serializable
data class ReliabilityResult(
    val score: Double,
    val reasoning: List<String>
)

@Serializable
enum class PriorityLevel { LOW, NORMAL, HIGH, URGENT }

@Serializable
data class CollectionPriority(
    val patientId: String,
    val priorityLevel: PriorityLevel,
    val reasoning: List<String>
)

@Serializable
data class FinancialScoreExplanation(
    val scoreName: String,
    val factors: List<String>,
    val penalties: List<String>,
    val strengths: List<String>
)

@Serializable
data class FinancialUXSignal(
    val message: String,
    val severity: String,
    val suggestedAction: String,
    val metadata: Map<String, String> = emptyMap()
)

@Serializable
enum class ActionType {
    QUICK_PAYMENT, ADD_PROCEDURE, OPEN_OBJECTIVE, CAPTURE_XRAY, 
    SCHEDULE_APPOINTMENT, RECONCILE_NOW, PRINT_REPORT
}

@Serializable
data class QuickAction(
    val label: String,
    val action: ActionType,
    val priority: Int,
    val metadata: Map<String, String> = emptyMap()
)



@Serializable
data class RecoveryUiMessage(
    val title: String,
    val description: String,
    val actionLabel: String? = null,
    val severity: String
)

@Serializable
enum class OperationalState { ONLINE, OFFLINE_SAFE, SYNCING, RECOVERING, DEGRADED_SAFE_MODE }

@Serializable
data class ClinicalWorkflowHint(
    val specialty: SpecialtyType,
    val suggestedNextStep: String,
    val confidence: Double,
    val reason: String? = null
)

@Serializable
data class RuntimeMetric(
    val metricName: String,
    val value: Double,
    val timestamp: Long = System.currentTimeMillis()
)

@Serializable
enum class EscalationLevel { NORMAL, WATCHLIST, ELEVATED, HIGH_RISK, CRITICAL }

@Serializable
enum class RecoveryStrategy {
    MONITOR,
    RESTRUCTURE_INSTALLMENTS,
    FREEZE_OPTIONS,
    UPFRONT_ONLY,
    LEGAL_NOTICE // Placeholder for extreme cases
}

@Serializable
data class DebtRecoveryProfile(
    val patientId: String,
    val generatedAt: Long,
    val totalOutstandingDebt: Double,
    val overdueAmount: Double,
    val escalationLevel: EscalationLevel,
    val collectionUrgencyScore: Double,
    val recoveryStrategy: RecoveryStrategy,
    val deterministicDigest: String
)

@Serializable
enum class RecommendationType {
    RESTRUCTURE,
    PRIORITIZE_CRITICAL,
    FREEZE_INSTALLMENTS,
    UPFRONT_REQUIREMENT,
    CONTINUE_STABLE
}

@Serializable
enum class UrgencyLevel { LOW, MEDIUM, HIGH, IMMEDIATE }

@Serializable
data class RecoveryRecommendation(
    val recommendationType: RecommendationType,
    val reasoning: List<String>,
    val urgency: UrgencyLevel
)

@Serializable
data class RecoveryExplanation(
    val escalationReasons: List<String>,
    val blockingFactors: List<String>,
    val recommendedActions: List<String>
)

@Serializable
enum class FinancialSignalType {
    OVERDUE_INSTALLMENT,
    HIGH_RISK_PATIENT,
    UNRESOLVED_OBJECTIVE,
    PAYMENT_INSTABILITY,
    LARGE_OUTSTANDING_BALANCE,
    INSTALLMENT_OVERLOAD,
    COLLECTION_PRIORITY,
    CRITICAL_RECOVERY_STATE
}

@Serializable
enum class SignalSeverity { INFO, WARNING, CRITICAL }

@Serializable
enum class ValidationSeverity { INFO, WARNING, CRITICAL, BLOCKING }

@Serializable
sealed class ValidationResult {
    @Serializable
    data class Success(val fingerprint: String = "") : ValidationResult()
    @Serializable
    data class Failure(
        val reason: String,
        val severity: ValidationSeverity,
        val inconsistencies: List<String> = emptyList(),
        val fingerprint: String = ""
    ) : ValidationResult()

    val isValid: Boolean get() = this is Success
}

@Serializable
enum class ValidationFailureType {
    REPLAY_DRIFT,
    ALLOCATION_MISMATCH,
    INSTALLMENT_DRIFT,
    OBJECTIVE_STATE_CONFLICT,
    RECOVERY_INCONSISTENCY,
    FINGERPRINT_MISMATCH
}

@Serializable
data class FinancialValidationReport(
    val patientId: String,
    val isSystemHealthy: Boolean,
    val failures: List<ValidationFailureType>,
    val summary: List<String>,
    val generatedAt: Long = System.currentTimeMillis()
)

@Serializable
data class IncomeEntry(
    val date: Long,
    val patientName: String,
    val amount: Double,
    val type: String,
    val id: String = ""
)

@Serializable
data class DiscountEntry(
    val date: Long,
    val patientName: String,
    val amount: Double,
    val description: String
)

@Serializable
data class DebtorEntry(
    val patientId: String,
    val patientName: String,
    val remainingAmount: Double,
    val oldestDebtDate: Long = 0L
)

@Serializable
data class DoctorShareEntry(
    val doctorName: String,
    val totalShare: Double,
    val casesCount: Int,
    val doctorUid: String
)

@Serializable
enum class ConflictType {
    PARTIAL_ALLOCATION_FAILURE,
    INSTALLMENT_COLLISION,
    REOPEN_CHAIN_CONFLICT,
    ORPHAN_ALLOCATION,
    REPLAY_DRIFT,
    DUPLICATE_SETTLEMENT,
    NEGATIVE_BALANCE_RISK,
    RECOVERY_INTERRUPTION
}

@Serializable
enum class ConflictSeverity { WARNING, CRITICAL, BLOCKING }

@Serializable
enum class ResolutionState { UNRESOLVED, RESOLVED, QUARANTINED }

@Serializable
data class FinancialConflict(
    val conflictId: String,
    val patientId: String,
    val detectedAt: Long,
    val conflictType: ConflictType,
    val severity: ConflictSeverity,
    val affectedEntities: List<String>,
    val resolutionState: ResolutionState
)

@Serializable
data class FinancialAttentionSignal(
    val patientId: String,
    val signalType: FinancialSignalType,
    val severity: SignalSeverity,
    val generatedAt: Long,
    val title: String,
    val description: String,
    val reasoning: List<String>
)

@Serializable
data class FinancialStatusSnapshot(
    val patientId: String,
    val financialHealth: FinancialHealthStatus,
    val outstandingBalance: Double,
    val overdueAmount: Double,
    val activeInstallments: Int,
    val unresolvedObjectives: Int,
    val urgencyLevel: UrgencyLevel
)

@Serializable
data class ToothSymptoms(
    val painLevel: Int = 0,
    val painTypes: List<String> = emptyList(),
    val duration: String = "",
    val extraSymptoms: List<String> = emptyList(),
    val diagnosis: String = "",
    val recommendedProcedure: String = "",
    val notes: String = ""
)

@Serializable
enum class ProcedureLifecycle {
    PROPOSED,
    ACTIVE,
    COMPLETED,
    CANCELLED
}

enum class ToothType { INCISOR, CANINE, PREMOLAR, MOLAR }

fun isPrimaryTooth(n: Int): Boolean = n in 51..85

fun getToothDisplayName(n:Int, isPrimary: Boolean): String {
    if (n == 0) return "Full Mouth"
    return if (isPrimary) {
        val num = n % 10
        when(num) {
            1 -> "A"; 2 -> "B"; 3 -> "C"; 4 -> "D"; 5 -> "E"; else -> ""
        }
    } else {
        (n % 10).toString()
    }
}

enum class DentalChartCategory {
    RESTORATIVE,
    ENDODONTIC,
    PROSTHODONTIC,
    SURGICAL,
    PERIODONTAL,
    APPLIANCE,
    GENERIC
}

fun ProcedureType?.toChartCategory(): DentalChartCategory = when (this) {
    ProcedureType.FILLING, ProcedureType.INLAY, ProcedureType.ONLAY, ProcedureType.OVERLAY,
    ProcedureType.SEALANT, ProcedureType.CARIES, ProcedureType.EXISTING_RESTO -> DentalChartCategory.RESTORATIVE

    ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.PULPOTOMY, ProcedureType.PULPECTOMY,
    ProcedureType.APEXIFICATION, ProcedureType.VITAL_PULP_THERAPY, ProcedureType.REVASCULARIZATION -> DentalChartCategory.ENDODONTIC

    ProcedureType.CROWN, ProcedureType.BRIDGE,
    ProcedureType.RPD, ProcedureType.COMPLETE_DENTURE,
    ProcedureType.VENEER, ProcedureType.RECEMENTATION, ProcedureType.ENDOCROWN, ProcedureType.IMPLANT_RESTORATION,
    ProcedureType.BITE_RAISING, ProcedureType.EXISTING_PROSTHO -> DentalChartCategory.PROSTHODONTIC

    ProcedureType.EXTRACTION, ProcedureType.IMPACTED_SURGERY, ProcedureType.ABSESS_DRAINAGE,
    ProcedureType.BONE_GRAFT, ProcedureType.SINUS_LIFT, ProcedureType.IMPLANT_PLACEMENT,
    ProcedureType.JAW_FRACTURE_FIX, ProcedureType.MISSING -> DentalChartCategory.SURGICAL

    ProcedureType.SCALING, ProcedureType.DEEP_SCALING, ProcedureType.GINGIVECTOMY, ProcedureType.GUM_GRAFT,
    ProcedureType.PERIODONTAL_CHART, ProcedureType.BLEACHING, ProcedureType.FLUORIDE,
    ProcedureType.PERIODONTAL_POCKET -> DentalChartCategory.PERIODONTAL

    ProcedureType.SPACE_MAINTAINER, ProcedureType.SPLINTING, ProcedureType.NIGHT_GUARD,
    ProcedureType.OCCLUSAL_SPLINT, ProcedureType.TMJ_THERAPY -> DentalChartCategory.APPLIANCE

    ProcedureType.FOLLOW_UP, ProcedureType.PEDO_GEN, ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX,
    ProcedureType.HOSPITAL_REFERRAL, ProcedureType.DRUG_PRESCRIPTION, ProcedureType.INTACT, ProcedureType.FRACTURED,
    ProcedureType.PERIAPICAL_LESION, ProcedureType.TOOTH_WEAR, ProcedureType.OTHER, null -> DentalChartCategory.GENERIC
}

@Serializable
data class TreatmentSession(
    @SerialName("id") val id: String = IdGenerator.transaction(),
    @SerialName("visitId") val visitId: String = "",
    @SerialName("date") val date: Long = System.currentTimeMillis(),
    @SerialName("title") val title: String = "",
    @SerialName("doctorId") val doctorId: String = "",
    @SerialName("doctorName") val doctorName: String = "",
    @SerialName("workDone") val workDone: String = "",
    @SerialName("notes") val notes: String = "",
    @SerialName("paidInSession") val paidInSession: Double = 0.0,
    @SerialName("discount") val discount: Double = 0.0,
    @SerialName("assistantFee") val assistantFee: Double = 0.0,
    @SerialName("labFee") val labFee: Double = 0.0,
    @SerialName("myShare") val myShare: Double = 0.0,
    @SerialName("partnerShare") val partnerShare: Double = 0.0,
    @SerialName("isSettled") val isSettled: Boolean = false,
    @SerialName("isFromWallet") val isFromWallet: Boolean = false,
    @SerialName("refund") val refund: Double = 0.0,
    @SerialName("xRayImages") val xRayImages: List<String> = emptyList(),
    @SerialName("clinicalSnapshotJson") val clinicalSnapshotJson: String? = null,
    @SerialName("phases") val phases: List<String> = emptyList(),
    @SerialName("restorativeSteps") val restorativeSteps: List<String> = emptyList()
)

data class FinancialSummary(
    val totalGlobal: Double = 0.0,
    val totalPaid: Double = 0.0,
    val totalRemaining: Double = 0.0,
    val totalDiscount: Double = 0.0,
    val totalRefund: Double = 0.0,
    val totalLabFee: Double = 0.0,
    val walletBalance: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val patientDebtSum: Double = 0.0,
    val walletBalanceSum: Double = 0.0,
    val totalIncome: Double = 0.0,
    val dailyData: List<Double> = emptyList(),
    val detailedIncomeList: List<IncomeEntry> = emptyList(),
    val doctorShares: List<DoctorShareEntry> = emptyList(),
    val debtorsList: List<DebtorEntry> = emptyList(),
    val discountList: List<DiscountEntry> = emptyList(),
    val netClinicProfit: Double = 0.0,
    val totalLabFees: Double = 0.0,
    val rctComplications: RctComplicationStats = RctComplicationStats(),
    val totalDiscounts: Double = 0.0,
    val revenueChangePct: Int = 0
)

data class VisitWithCalculatedFinance(
    val visit: VisitEntity,
    val calculatedCost: Double,
    val calculatedPaid: Double,
    val calculatedDue: Double
)

@Serializable
data class ClinicStats(
    val selectedPeriodGrossIncome: Double = 0.0,
    val totalCollections: Double = 0.0,
    val selectedPeriodNetIncome: Double = 0.0,
    val todayIncome: Double = 0.0,
    val yesterdayIncome: Double = 0.0,
    val totalPatientDebt: Double = 0.0,
    val totalPatients: Int = 0,
    val totalVisits: Int = 0,
    val totalLabExpenses: Double = 0.0,
    val totalGeneralExpenses: Double = 0.0,
    val totalCombinedExpenses: Double = 0.0,
    val totalDiscounts: Double = 0.0,
    val discountList: List<DiscountEntry> = emptyList(),
    val detailedIncomeList: List<IncomeEntry> = emptyList(),
    val debtorsList: List<DebtorEntry> = emptyList(),
    val doctorShares: List<DoctorShareEntry> = emptyList(),
    val sourceBreakdown: Map<TransactionSource, Double> = emptyMap(),
    val monthlyTrend: List<Triple<String, Double, Double>> = emptyList(),
    val topProcedures: List<ProcedureStat> = emptyList(),
    val rctComplications: RctComplicationStats = RctComplicationStats(),
    val isLoading: Boolean = false,
    val error: String? = null
)

@Serializable
data class ProcedureStat(
    val name: String,
    val count: Int,
    val totalRevenue: Double,
    val percentage: Float
)

@Serializable
data class RctComplicationStats(
    val totalRct: Int = 0,
    val brokenFiles: Int = 0,
    val ledges: Int = 0,
    val perforations: Int = 0
)

fun getChartTypeByAge(age: Int): ChartType {
    return when {
        age <= 6 -> ChartType.PRIMARY
        age <= 12 -> ChartType.MIXED
        else -> ChartType.PERMANENT
    }
}

fun resolveChartType(patient: PatientEntity?, manualChartType: ChartType? = null): ChartType {
    return manualChartType ?: if (patient == null || patient.age <= 0) ChartType.PERMANENT else getChartTypeByAge(patient.age)
}

fun toothTypeUniversal(n: Int): ToothType {
    val num = n % 10
    return when {
        num >= 6 -> ToothType.MOLAR
        num >= 4 -> ToothType.PREMOLAR
        num == 3 -> ToothType.CANINE
        else -> ToothType.INCISOR
    }
}

enum class ChartType { PRIMARY, MIXED, PERMANENT }



@Serializable
enum class MigrationStatus {
    NOT_STARTED, IN_PROGRESS, PARTIAL, COMPLETED, FAILED, VERIFIED
}

data class DashboardStats(
    val totalPatients: Int = 0,
    val upcomingAppointments: Int = 0,
    val monthlyVisits: Int = 0
)

enum class PatientFilter(val label: String, val labelAr: String) {
    ALL("All", "الكل"),
    WITH_DEBT("Has Debt", "عنده دين"),
    WITH_WALLET("Has Wallet", "في محفظة"),
    ACTIVE("Active Cases", "حالات نشطة"),
    VIP("VIP", "VIP"),
    MEDICAL_ALERT("Medical Alert", "تنبيه طبي"),
    NO_VISIT_30("No Visit 30d", "مش جاي ٣٠ يوم")
}

enum class SortMode { NAME_AZ, NAME_ZA, LAST_VISIT, HIGHEST_DEBT }

enum class FillingMaterial(val label: String, val variant: String) {
    COMPOSITE("Composite", "COMPOSITE"),
    AMALGAM("Amalgam", "AMALGAM"),
    GIC("GIC", "GIC"),
    RESIN_CEMENT("Resin Cement", "RESIN_CEMENT"),
    IRM("IRM — Temporary", "IRM")
}

val String.materialLabel: String
    get() = FillingMaterial.entries.find { it.name.equals(this, true) || it.variant.equals(this, true) }?.label ?: this

val String.materialVariant: String
    get() = FillingMaterial.entries.find { it.name.equals(this, true) || it.variant.equals(this, true) }?.variant ?: this

enum class CariesDepth(val label: String) {
    ENAMEL("Enamel Only"),
    DENTIN("Dentin"),
    NEAR_PULP("Near Pulp"),
    PULP_EXPOSURE("Pulp Exposure")
}

enum class UnitRole(val label: String, val labelAr: String) {
    ABUTMENT("Abutment", "ركيزة"),
    PONTIC("Pontic", "جسر"),
    CANTILEVER("Cantilever", "كانتيليفر")
}

enum class ProsthoMaterial(val label: String) {
    ZIRCONIA("Zirconia"),
    EMAX("E.max"),
    PFM("PFM"),
    ALL_CERAMIC("All-Ceramic"),
    ACRYLIC("Acrylic"),
    METAL("Metal")
}

enum class RpdDesign(val label: String) {
    KENNEDY_I("Kennedy Class I"),
    KENNEDY_II("Kennedy Class II"),
    KENNEDY_III("Kennedy Class III"),
    KENNEDY_IV("Kennedy Class IV")
}

@Serializable
data class ProsthoUnit(
    @SerialName("toothNumber") val toothNumber: Int,
    @SerialName("role") val role: UnitRole = UnitRole.ABUTMENT,
    @SerialName("isPrepared") val isPrepared: Boolean = false,
    @SerialName("impressionTaken") val impressionTaken: Boolean = false
)

@Serializable
data class PrescriptionVersion(
    val versionNumber: Int = 0,
    val sentAt: String = "",
    val sentText: String = "",
    val drugs: List<ProcedureDetails.PrescriptionDetails.DrugEntry> = emptyList(),
    val linkedProcedureId: String = "",
    val notes: String = ""
)

@Serializable
sealed class ProcedureDetails {
    abstract val xRayImages: List<String>
    abstract val sessions: List<TreatmentSession>
    open val surfaces: List<String> get() = emptyList()

    fun copyWithSessions(newSessions: List<TreatmentSession>): ProcedureDetails =
        ProcedureSerializer.copyWithSessions(this, newSessions)

    fun copyWithXRayImages(newImages: List<String>): ProcedureDetails =
        ProcedureSerializer.copyWithXRayImages(this, newImages)

    @Serializable
    @SerialName("biopsy")
    data class BiopsyDetails(
        val site: String = "",
        val type: String = "Incisional",
        val labName: String = "",
        val result: String = "",
        val notes: String = "",
        val linkedTeeth: List<Int> = emptyList(),
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("prescription")
    data class PrescriptionDetails(
        val drugs: List<DrugEntry> = emptyList(),
        val notes: String = "",
        val linkedProcedureId: String = "",
        val sentAt: String = "",
        val sentAtEver: String = "",
        val sentText: String = "",
        val previousSends: List<String> = emptyList(),
        val versions: List<PrescriptionVersion> = emptyList(),
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails() {
        @Serializable
        data class DrugEntry(val name: String, val dose: String, val frequency: String, val duration: String)

        fun applyEdit(
            newDrugs: List<DrugEntry> = this.drugs,
            newNotes: String = this.notes,
            newLinkedProcedureId: String = this.linkedProcedureId
        ): PrescriptionDetails {
            val contentChanged = (newDrugs != this.drugs || newNotes != this.notes || newLinkedProcedureId != this.linkedProcedureId)
            val updatedEver = this.sentAtEver.ifBlank { this.sentAt }
            if (this.sentAt.isNotBlank() && contentChanged) {
                val snapshot = "${this.sentAt}|${this.sentText}"
                return this.copy(
                    drugs = newDrugs,
                    notes = newNotes,
                    linkedProcedureId = newLinkedProcedureId,
                    sentAt = "",
                    sentAtEver = updatedEver,
                    sentText = "",
                    previousSends = this.previousSends + snapshot
                )
            }
            return this.copy(
                drugs = newDrugs,
                notes = newNotes,
                linkedProcedureId = newLinkedProcedureId,
                sentAtEver = updatedEver
            )
        }
    }

    @Serializable
    @SerialName("referral")
    data class ReferralDetails(
        val hospital: String = "",
        val department: String = "",
        val reason: String = "",
        val urgency: String = "Normal",
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("fluoride")
    data class FluorideDetails(
        val agent: String = "VARNISH",
        val method: String = "TRAY",
        val isolation: String = "COTTON_ROLLS",
        val indications: List<String> = emptyList(),
        val recallMonths: Int = 0,
        val notes: String = "",
        val linkedTeeth: List<Int> = emptyList(),
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("sealant")
    data class SealantDetails(
        val material: String = "RESIN_LIGHT",
        val filled: Boolean = true,
        val steps: List<String> = emptyList(),
        val retention: String = "COMPLETE",
        val recallMonths: Int = 0,
        val notes: String = "",
        val linkedTeeth: List<Int> = emptyList(),
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("pedo_visit")
    data class PedoVisitDetails(
        val ageYears: Int = 0,
        val ageMonths: Int = 0,
        val cooperation: String = "COOPERATIVE",
        val parentInRoom: Boolean = true,
        val preventionDone: List<String> = emptyList(),
        val cariesRisk: String = "LOW",
        val recallMonths: Int = 0,
        val notes: String = "",
        val linkedTeeth: List<Int> = emptyList(),
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("tmd")
    data class TmdDetails(
        val symptoms: String = "",
        val diagnosis: String = "",
        val splintType: String = "",
        val exerciseAssigned: Boolean = false,
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("appliance")
    data class ApplianceDetails(
        val type: String = "",
        val material: String = "",
        val activationDate: Long? = null,
        val notes: String = "",
        val linkedTeeth: List<Int> = emptyList(),
        override val xRayImages: List<String> = emptyList(),
        override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("filling")
    data class FillingDetails(
        @SerialName("material") val material: String = "COMPOSITE",
        @SerialName("shade") val shade: String = "",
        @SerialName("surfaces") override val surfaces: List<String> = emptyList(),
        @SerialName("cariesDepth") val cariesDepth: CariesDepth = CariesDepth.ENAMEL,
        @SerialName("baseUsed") val baseUsed: String = "",
        @SerialName("dme") val dme: Boolean = false,
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList(),
        @SerialName("cariesRemovalMethod") val cariesRemovalMethod: String = "",
        @SerialName("isolation") val isolation: String = "",
        @SerialName("matrix") val matrix: String = "",
        @SerialName("complications") val complications: List<ComplicationTag> = emptyList(),
        @SerialName("followUpReviewDate") val followUpReviewDate: Long? = null
    ) : ProcedureDetails() {
        constructor(
            material: FillingMaterial,
            shade: String = "",
            surfaces: List<String> = emptyList(),
            cariesDepth: CariesDepth = CariesDepth.ENAMEL,
            baseUsed: String = "",
            dme: Boolean = false,
            notes: String = "",
            linkedTeeth: List<Int> = emptyList(),
            xRayImages: List<String> = emptyList(),
            sessions: List<TreatmentSession> = emptyList(),
            cariesRemovalMethod: String = "",
            isolation: String = "",
            matrix: String = "",
            complications: List<ComplicationTag> = emptyList(),
            followUpReviewDate: Long? = null
        ) : this(
            material = material.name,
            shade = shade,
            surfaces = surfaces,
            cariesDepth = cariesDepth,
            baseUsed = baseUsed,
            dme = dme,
            notes = notes,
            linkedTeeth = linkedTeeth,
            xRayImages = xRayImages,
            sessions = sessions,
            cariesRemovalMethod = cariesRemovalMethod,
            isolation = isolation,
            matrix = matrix,
            complications = complications,
            followUpReviewDate = followUpReviewDate
        )

        @Serializable
        data class ComplicationTag(
            @SerialName("tag") val tag: String = "",
            @SerialName("detail") val detail: String = ""
        )
    }

    @Serializable
    @SerialName("rct")
    data class RctDetails(
        @SerialName("rootCanals") val rootCanals: List<RootCanalConfig> = emptyList(),
        @SerialName("canals") val legacyCanals: List<Canal>? = null,
        @SerialName("rotarySystem") val rotarySystem: String = "",
        @SerialName("irrigation") val irrigation: String = "",
        @SerialName("obturationType") val obturationType: String = "",
        @SerialName("postAndCore") val postAndCore: PostCoreData? = null,
        @SerialName("apexLocator") val apexLocator: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("brokenFile") val brokenFile: BrokenFileData? = null,
        @SerialName("ledgeData") val ledgeData: LedgeData? = null,
        @SerialName("perforationData") val perforationData: PerforData? = null,
        @SerialName("hypochloriteAccident") val hypochloriteAccident: HypochloriteData? = null,
        @SerialName("verticalFracture") val verticalFracture: Boolean = false,
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList(),
        // Retreatment
        val prevObturationMaterial: String = "",
        val removalStatus: String = "",
        val retreatmentReason: String = "",

        // Apexification
        val apexStatus: String = "",
        val apexProtocol: String = "",
        val mtaPlacementDone: Boolean = false,
        val apicalBarrierConfirmed: Boolean = false,

        // VPT
        val vptMaterial: String = "",
        val exposureType: String = "",

        // Revascularization
        val revascMedication: String = "",
        val revascScaffold: String = "",
        val revascBarrierMaterial: String = "",
        val bloodClotAchieved: Boolean = false,
        @SerialName("accessType") val accessType: String = "",
        @SerialName("accessComplete") val accessComplete: Boolean? = null
    ) : ProcedureDetails() {
        constructor(
            canals: List<Canal>,
            rotarySystem: String = "",
            irrigation: String = "",
            obturationType: String = "",
            postAndCore: PostCoreData? = null,
            apexLocator: String = "",
            notes: String = "",
            brokenFile: BrokenFileData? = null,
            ledgeData: LedgeData? = null,
            perforationData: PerforData? = null,
            hypochloriteAccident: HypochloriteData? = null,
            verticalFracture: Boolean = false,
            linkedTeeth: List<Int> = emptyList(),
            xRayImages: List<String> = emptyList(),
            sessions: List<TreatmentSession> = emptyList(),
            prevObturationMaterial: String = "",
            removalStatus: String = "",
            retreatmentReason: String = "",
            apexStatus: String = "",
            apexProtocol: String = "",
            mtaPlacementDone: Boolean = false,
            apicalBarrierConfirmed: Boolean = false,
            vptMaterial: String = "",
            exposureType: String = "",
            revascMedication: String = "",
            revascScaffold: String = "",
            revascBarrierMaterial: String = "",
            bloodClotAchieved: Boolean = false,
            accessType: String = "",
            accessComplete: Boolean? = null
        ) : this(
            rootCanals = listOf(RootCanalConfig("Root 1", canals)),
            legacyCanals = null,
            rotarySystem = rotarySystem,
            irrigation = irrigation,
            obturationType = obturationType,
            postAndCore = postAndCore,
            apexLocator = apexLocator,
            notes = notes,
            brokenFile = brokenFile,
            ledgeData = ledgeData,
            perforationData = perforationData,
            hypochloriteAccident = hypochloriteAccident,
            verticalFracture = verticalFracture,
            linkedTeeth = linkedTeeth,
            xRayImages = xRayImages,
            sessions = sessions,
            prevObturationMaterial = prevObturationMaterial,
            removalStatus = removalStatus,
            retreatmentReason = retreatmentReason,
            apexStatus = apexStatus,
            apexProtocol = apexProtocol,
            mtaPlacementDone = mtaPlacementDone,
            apicalBarrierConfirmed = apicalBarrierConfirmed,
            vptMaterial = vptMaterial,
            exposureType = exposureType,
            revascMedication = revascMedication,
            revascScaffold = revascScaffold,
            revascBarrierMaterial = revascBarrierMaterial,
            bloodClotAchieved = bloodClotAchieved,
            accessType = accessType,
            accessComplete = accessComplete
        )

        @Serializable
        data class RootCanalConfig(
            @SerialName("rootName") val rootName: String,
            @SerialName("canals") val canals: List<Canal> = emptyList()
        )

        val effectiveRootCanals: List<RootCanalConfig>
            get() {
                if (rootCanals.isNotEmpty()) return rootCanals
                if (!legacyCanals.isNullOrEmpty()) {
                    return listOf(RootCanalConfig("Unspecified Root (Legacy)", legacyCanals))
                }
                return emptyList()
            }

        val canals: List<Canal>
            get() = effectiveRootCanals.flatMap { it.canals }

        @Serializable
        data class Canal(
            @SerialName("name") val name: String,
            @SerialName("workingLengthMm") val workingLengthMm: String = "",
            @SerialName("refPoint") val refPoint: String = "",
            @SerialName("maf") val maf: String = "",
            @SerialName("masterCone") val masterCone: String = "",
            @SerialName("coneSize") val coneSize: String = "",
            @SerialName("obturated") val obturated: Boolean = false,
            @SerialName("isCustom") val isCustom: Boolean = false
        )

        @Serializable
        data class PostCoreData(
            @SerialName("postType") val postType: String = "",
            @SerialName("coreMaterial") val coreMaterial: String = "",
            @SerialName("done") val done: Boolean = false
        )

        @Serializable
        data class HypochloriteData(
            @SerialName("canal") val canal: String = "",
            @SerialName("management") val management: String = ""
        )

        @Serializable
        data class BrokenFileData(
            @SerialName("size") val size: String = "", 
            @SerialName("location") val location: String = "Middle", 
            @SerialName("action") val action: String = "No Action"
        )
        @Serializable
        data class LedgeData(
            @SerialName("location") val location: String = "Middle", 
            @SerialName("status") val status: String = "Negotiated"
        )
        @Serializable
        data class PerforData(
            @SerialName("location") val location: String = "Furcation", 
            @SerialName("repairMaterial") val repairMaterial: String = "MTA"
        )
    }

    @Serializable
    @SerialName("extraction")
    data class ExtractionDetails(
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList(),
        @SerialName("extractionType") val extractionType: String = "",
        @SerialName("anesthesiaAgent") val anesthesiaAgent: String = "",
        @SerialName("anesthesiaCartridges") val anesthesiaCartridges: String = "",
        @SerialName("medicalAlertsChecked") val medicalAlertsChecked: Boolean = false,
        @SerialName("technique") val technique: List<String> = emptyList(),
        @SerialName("fracturedRoot") val fracturedRoot: Boolean = false,
        @SerialName("fracturedRootNote") val fracturedRootNote: String = "",
        @SerialName("bleedingControl") val bleedingControl: List<String> = emptyList(),
        @SerialName("socketPacked") val socketPacked: Boolean = false,
        @SerialName("socketPackingMaterial") val socketPackingMaterial: String = "",
        @SerialName("socketState") val socketState: String = "",
        @SerialName("instructionsSent") val instructionsSent: List<String> = emptyList(),
        @SerialName("instructionsSentAt") val instructionsSentAt: Long? = null,
        @SerialName("reviewDate") val reviewDate: Long? = null,
        @SerialName("sutureRemovalRequired") val sutureRemovalRequired: Boolean = false,
        @SerialName("complications") val complications: List<ProcedureDetails.FillingDetails.ComplicationTag> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("impacted_surgery")
    data class ImpactedSurgeryDetails(
        @SerialName("surgicalApproach") val surgicalApproach: String = "",
        @SerialName("flapDesign") val flapDesign: String = "",
        @SerialName("boneRemoval") val boneRemoval: Boolean = false,
        @SerialName("sectioning") val sectioning: Boolean = false,
        @SerialName("impactionPosition") val impactionPosition: String = "",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("abscess_drainage")
    data class AbscessDrainageDetails(
        @SerialName("drainageSite") val drainageSite: String = "",
        @SerialName("incisionType") val incisionType: String = "",
        @SerialName("findings") val findings: String = "",
        @SerialName("irrigationUsed") val irrigationUsed: String = "",
        @SerialName("drainPlaced") val drainPlaced: Boolean = false,
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("bone_graft")
    data class BoneGraftDetails(
        @SerialName("graftSite") val graftSite: String = "",
        @SerialName("graftMaterial") val graftMaterial: String = "",
        @SerialName("graftSource") val graftSource: String = "",
        @SerialName("membraneUsed") val membraneUsed: Boolean = false,
        @SerialName("donorSite") val donorSite: String = "",
        @SerialName("quantityCc") val quantityCc: String = "",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("sinus_lift")
    data class SinusLiftDetails(
        @SerialName("approach") val approach: String = "",
        @SerialName("membraneIntegrity") val membraneIntegrity: String = "Intact",
        @SerialName("graftMaterial") val graftMaterial: String = "",
        @SerialName("augmentationHeightMm") val augmentationHeightMm: String = "",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("implant_placement")
    data class ImplantPlacementDetails(
        @SerialName("implantReference") val implantReference: String = "",
        @SerialName("manufacturer") val manufacturer: String = "",
        @SerialName("implantSystem") val implantSystem: String = "",
        @SerialName("diameterMm") val diameterMm: String = "",
        @SerialName("lengthMm") val lengthMm: String = "",
        @SerialName("platform") val platform: String = "",
        @SerialName("lotOrReferenceNo") val lotOrReferenceNo: String = "",
        @SerialName("serialNumber") val serialNumber: String = "",
        @SerialName("insertionTorqueNcm") val insertionTorqueNcm: String = "",
        @SerialName("stabilityIsq") val stabilityIsq: String = "",
        @SerialName("healingComponent") val healingComponent: String = "",
        @SerialName("stage") val stage: String = "1st Stage",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("implant_restoration")
    data class ImplantRestorationDetails(
        @SerialName("implantReferenceRef") val implantReferenceRef: String = "",
        @SerialName("abutmentType") val abutmentType: String = "",
        @SerialName("restorationType") val restorationType: String = "Crown",
        @SerialName("torqueNcm") val torqueNcm: String = "",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("jaw_fracture_fix")
    data class JawFractureFixDetails(
        @SerialName("fractureSite") val fractureSite: String = "",
        @SerialName("characteristics") val characteristics: String = "",
        @SerialName("reductionMethod") val reductionMethod: String = "",
        @SerialName("fixationMethod") val fixationMethod: String = "",
        @SerialName("hardwareUsed") val hardwareUsed: String = "",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("prosth")
    data class ProsthodonticDetails(
        @SerialName("material") val material: ProsthoMaterial = ProsthoMaterial.ZIRCONIA,
        @SerialName("shade") val shade: String = "",
        @SerialName("units") val units: List<ProsthoUnit> = emptyList(),
        @SerialName("labOrderId") val labOrderId: String = "",
        @SerialName("ponticDesign") val ponticDesign: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList(),
        @SerialName("arch") val arch: String = ""
    ) : ProcedureDetails()

    @Serializable
    @SerialName("resto_indirect")
    data class RestorativeIndirectDetails(
        @SerialName("material") val material: ProsthoMaterial = ProsthoMaterial.ZIRCONIA,
        @SerialName("shade") val shade: String = "",
        @SerialName("labOrderId") val labOrderId: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("rpd")
    data class RpdDetails(
        @SerialName("design") val design: String = "",
        @SerialName("kennedyClass") val kennedyClass: String = "",
        @SerialName("teethPresent") val teethPresent: List<Int> = emptyList(),
        @SerialName("missingTeeth") val missingTeeth: List<Int> = emptyList(),
        @SerialName("restTeeth") val restTeeth: List<Int> = emptyList(),
        @SerialName("clasps") val clasps: List<Int> = emptyList(),
        @SerialName("frameworkMaterial") val frameworkMaterial: String = "CrCo",
        @SerialName("teethShade") val teethShade: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("scaling")
    data class ScalingDetails(
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("general")
    data class GeneralProcedureDetails(
        @SerialName("workType") val workType: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()
    
    @Serializable
    @SerialName("pulpotomy")
    data class PulpotomyDetails(
        @SerialName("material") val material: String = "", 
        @SerialName("notes") val notes: String = "", 
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(), 
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()
    
    @Serializable
    @SerialName("pulpectomy")
    data class PulpectomyDetails(
        @SerialName("material") val material: String = "", 
        @SerialName("notes") val notes: String = "", 
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(), 
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("vital_pulp")
    data class VitalPulpDetails(
        @SerialName("material") val material: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("pedo_gen")
    data class PedoDetails(
        @SerialName("material") val material: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    data class PerioSiteData(
        @SerialName("site") val site: String = "", // "MB", "B", "DB", "ML", "L", "DL"
        @SerialName("probingDepth") val probingDepth: Int = 0,
        @SerialName("bleedingOnProbing") val bleedingOnProbing: Boolean = false,
        @SerialName("gingivalMargin") val gingivalMargin: Int = 0,
        @SerialName("plaque") val plaque: Boolean = false,
        @SerialName("calculus") val calculus: Boolean = false,
        @SerialName("suppuration") val suppuration: Boolean = false
    )

    @Serializable
    data class PerioToothData(
        @SerialName("toothNumber") val toothNumber: Int = 0,
        @SerialName("sites") val sites: Map<String, PerioSiteData> = emptyMap(),
        @SerialName("mobility") val mobility: Int = 0,
        @SerialName("furcation") val furcation: Int = 0
    )

    @Serializable
    @SerialName("perio")
    data class PeriodontalDetails(
        @SerialName("teethData") val teethData: Map<String, PerioToothData> = emptyMap(),
        @SerialName("examScope") val examScope: String = "FULL_MOUTH",
        @SerialName("pocketDepths") val pocketDepths: Map<String, List<Int>> = emptyMap(),
        @SerialName("bop") val bop: Map<String, List<Boolean>> = emptyMap(),
        @SerialName("mobility") val mobility: Map<String, Int> = emptyMap(),
        @SerialName("furcation") val furcation: Map<String, Int> = emptyMap(),
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("deep_scaling")
    data class DeepScalingDetails(
        @SerialName("anesthesiaUsed") val anesthesiaUsed: String = "",
        @SerialName("findings") val findings: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("gingivectomy")
    data class GingivectomyDetails(
        @SerialName("indication") val indication: String = "",
        @SerialName("technique") val technique: String = "",
        @SerialName("anesthesia") val anesthesia: String = "",
        @SerialName("hemostasis") val hemostasis: String = "",
        @SerialName("sutures") val sutures: String = "",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    @Serializable
    @SerialName("gum_graft")
    data class GumGraftDetails(
        @SerialName("recipientSite") val recipientSite: String = "",
        @SerialName("graftType") val graftType: String = "",
        @SerialName("donorSite") val donorSite: String = "",
        @SerialName("membrane") val membrane: String = "",
        @SerialName("sutures") val sutures: String = "",
        @SerialName("complications") val complications: String = "",
        @SerialName("notes") val notes: String = "",
        @SerialName("linkedTeeth") val linkedTeeth: List<Int> = emptyList(),
        @SerialName("xRayImages") override val xRayImages: List<String> = emptyList(),
        @SerialName("sessions") override val sessions: List<TreatmentSession> = emptyList()
    ) : ProcedureDetails()

    companion object {
        fun parse(detailsJson: String, type: ProcedureType): ProcedureDetails =
            ProcedureSerializer.parse(detailsJson, type)

        fun encode(details: ProcedureDetails): String =
            ProcedureSerializer.encode(details)

        fun default(type: ProcedureType): ProcedureDetails =
            ProcedureSerializer.default(type)
    }
}

fun buildPrescriptionWhatsAppMessage(
    details: ProcedureDetails.PrescriptionDetails,
    dateMillis: Long = System.currentTimeMillis(),
    headerPrefix: String,
    notesLabel: String
): String {
    val dateStr = java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US).format(java.util.Date(dateMillis))
    val sb = StringBuilder()
    sb.append("$headerPrefix $dateStr")

    val validDrugs = details.drugs.filter { it.name.isNotBlank() }
    validDrugs.forEachIndexed { index, drug ->
        val num = index + 1
        sb.append("\n$num. ${drug.name} — ${drug.dose} / ${drug.frequency} — ${drug.duration}")
    }

    if (details.notes.isNotBlank()) {
        sb.append("\n\n$notesLabel ${details.notes.trim()}")
    }

    return sb.toString()
}

fun validateAndBuildWhatsAppNumber(phone: String?): String? {
    if (phone.isNullOrBlank()) return null
    val cleaned = phone.replace(" ", "").replace("-", "").replace("(", "").replace(")", "").trim()
    if (cleaned.length == 11 && cleaned.startsWith("01") && cleaned.all { it.isDigit() }) {
        return "20" + cleaned.drop(1)
    }
    return null
}

fun handlePrescriptionSend(
    details: ProcedureDetails.PrescriptionDetails,
    messageBody: String,
    success: Boolean,
    timestamp: String = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())
): ProcedureDetails.PrescriptionDetails {
    return if (success) {
        details.copy(sentAt = timestamp, sentAtEver = timestamp.ifBlank { details.sentAtEver }, sentText = messageBody)
    } else {
        details
    }
}

object EndodonticAnatomyResolver {
    fun resolve(toothNumber: Int): List<ProcedureDetails.RctDetails.RootCanalConfig> {
        val normalizedTooth = if (toothNumber > 0) toothNumber else 36
        return when (normalizedTooth) {
            // Maxillary Molars
            16, 17, 18, 26, 27, 28 -> listOf(
                ProcedureDetails.RctDetails.RootCanalConfig("Mesiobuccal Root", listOf(ProcedureDetails.RctDetails.Canal("MB"), ProcedureDetails.RctDetails.Canal("MB2"))),
                ProcedureDetails.RctDetails.RootCanalConfig("Distobuccal Root", listOf(ProcedureDetails.RctDetails.Canal("DB"))),
                ProcedureDetails.RctDetails.RootCanalConfig("Palatal Root", listOf(ProcedureDetails.RctDetails.Canal("P")))
            )
            // Mandibular Molars
            36, 37, 38, 46, 47, 48 -> listOf(
                ProcedureDetails.RctDetails.RootCanalConfig("Mesial Root", listOf(ProcedureDetails.RctDetails.Canal("MB"), ProcedureDetails.RctDetails.Canal("ML"))),
                ProcedureDetails.RctDetails.RootCanalConfig("Distal Root", listOf(ProcedureDetails.RctDetails.Canal("DB"), ProcedureDetails.RctDetails.Canal("DL")))
            )
            // Maxillary Premolars
            14, 15, 24, 25 -> listOf(
                ProcedureDetails.RctDetails.RootCanalConfig("Buccal Root", listOf(ProcedureDetails.RctDetails.Canal("B"))),
                ProcedureDetails.RctDetails.RootCanalConfig("Palatal Root", listOf(ProcedureDetails.RctDetails.Canal("P")))
            )
            else -> listOf(
                ProcedureDetails.RctDetails.RootCanalConfig("Root 1", listOf(ProcedureDetails.RctDetails.Canal("Main")))
            )
        }
    }
}

sealed class TimelineEntry {
    abstract val timestamp: Long
    data class VisitEntry(val visit: VisitWithCalculatedFinance) : TimelineEntry() {
        override val timestamp: Long get() = visit.visit.visitDate
    }
    data class LabEntry(val order: LabOrderEntity) : TimelineEntry() {
        override val timestamp: Long get() = order.sentDate
    }
    data class PlanEntry(val records: List<ToothRecordEntity>) : TimelineEntry() {
        override val timestamp: Long get() = records.maxOfOrNull { if (it.creationTimestamp > 0L) it.creationTimestamp else it.updatedAt } ?: Long.MAX_VALUE
    }
    data class LedgerEntry(val entry: com.aoclinic.data.db.LedgerEntry) : TimelineEntry() {
        override val timestamp: Long get() = entry.date
    }
    data class ProcedureEntry(val record: ToothRecordEntity) : TimelineEntry() {
        override val timestamp: Long get() = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
    }
    data class FindingEntry(val record: ToothRecordEntity) : TimelineEntry() {
        override val timestamp: Long get() = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
    }
    data class ConditionEntry(val record: ToothRecordEntity) : TimelineEntry() {
        override val timestamp: Long get() = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
    }
    data class ExaminationEntry(val record: ToothRecordEntity) : TimelineEntry() {
        override val timestamp: Long get() = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
    }
    data class DiagnosticEntry(val record: ToothRecordEntity) : TimelineEntry() {
        override val timestamp: Long get() = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
    }
    data class ArtifactEntry(val record: ToothRecordEntity) : TimelineEntry() {
        override val timestamp: Long get() = if (record.creationTimestamp > 0L) record.creationTimestamp else record.updatedAt
    }
    data class AppointmentEntry(val appointment: AppointmentEntity) : TimelineEntry() {
        override val timestamp: Long get() = appointment.date
    }
    data class ClinicalEventEntry(val event: ClinicalProcedureEvent) : TimelineEntry() {
        override val timestamp: Long get() = event.timestamp
    }
    data class FactEntry(val fact: ClinicalFactEntity) : TimelineEntry() {
        override val timestamp: Long get() = fact.timestamp
    }
}

fun List<ToothRecordEntity>.currentRecordForTooth(toothNumber: Int): ToothRecordEntity? {
    return this.filter { 
        it.toothNumber == toothNumber && 
        !it.isDeleted && 
        it.status != RecordStatus.CANCELLED 
    }.maxByOrNull { 
        if (it.creationTimestamp > 0L) it.creationTimestamp else it.updatedAt 
    }
}
