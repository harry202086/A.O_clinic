package com.aoclinic.data.db

import androidx.room.*
import kotlinx.serialization.Serializable
import com.google.firebase.firestore.PropertyName
import com.aoclinic.domain.*
import com.aoclinic.system.IdGenerator

@Serializable
@Entity(
    tableName = "visits",
    indices = [
        Index("patientId"),
        Index("objectiveId"),
        Index(value = ["patientId", "visitDate"])
    ]
)
data class VisitEntity(
    @PrimaryKey val id: String = IdGenerator.visit(),
    val patientId: String = "",
    val clinicId: String = "",
    val objectiveId: String? = null,
    val groupId: String? = null,
    val patientName: String = "",
    val visitDate: Long = 0,
    val complaint: String = "",
    val notes: String = "",
    val treatmentPlan: String = "",
    val prescription: String = "",
    val status: EncounterStatus = EncounterStatus.OPEN,
    val attendingProviderId: String? = null,

    @get:PropertyName("closed")
    @set:PropertyName("closed")
    var isClosed: Boolean = false,

    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
) {
    val appointmentId: String? get() = objectiveId
}

@Serializable
@Entity(
    tableName = "tooth_records",
    indices = [
        Index("visitId"),
        Index(value = ["visitId", "toothNumber"]),
        Index("status"),
        Index("clinicId"),
        Index("caseId")
    ]
)
data class ToothRecordEntity(
    @PrimaryKey val id: String = IdGenerator.record(),
    val visitId: String = "",
    val caseId: String? = null,
    val clinicId: String,
    val objectiveId: String? = null,
    val groupId: String? = null,
    val toothNumber: Int = 0,
    val procedureType: ProcedureType = ProcedureType.FILLING,
    val status: RecordStatus = RecordStatus.ACTIVE,
    val detailsJson: String = "",
    val cost: Double = 0.0,
    @ColumnInfo(name = "costPiastres", defaultValue = "0")
    val costPiastres: Long = 0,
    val discount: Double = 0.0,
    @ColumnInfo(name = "discountPiastres", defaultValue = "0")
    val discountPiastres: Long = 0,
    val doctorId: String = "",
    val doctorName: String = "",
    val doctorShareAmount: Double = 0.0,
    val symptomsJson: String = "{}",
    val snapshotPrice: Double = 0.0,
    @ColumnInfo(name = "snapshotPricePiastres", defaultValue = "0")
    val snapshotPricePiastres: Long = 0,
    val snapshotVariant: String = "DEFAULT",
    val refund: Double = 0.0,
    @ColumnInfo(name = "refundPiastres", defaultValue = "0")
    val refundPiastres: Long = 0,

    @get:PropertyName("closed")
    @set:PropertyName("closed")
    var isClosed: Boolean = false,

    @get:PropertyName("totalCost")
    @set:PropertyName("totalCost")
    var totalCost: Double = 0.0,
    @ColumnInfo(name = "totalCostPiastres", defaultValue = "0")
    val totalCostPiastres: Long = 0,
    @get:PropertyName("amountPaid")
    @set:PropertyName("amountPaid")
    var amountPaid: Double = 0.0,
    @ColumnInfo(name = "amountPaidPiastres", defaultValue = "0")
    val amountPaidPiastres: Long = 0,

    var creationTimestamp: Long = 0,
    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
)

@Serializable
@Entity(
    tableName = "media",
    indices = [Index("clinicId"), Index("visitId"), Index("patientId")]
)
data class MediaEntity(
    @PrimaryKey val id: String = IdGenerator.media(),
    val clinicId: String = "",
    val patientId: String = "",
    val visitId: String = "",
    val procedureId: String? = null,
    val caseId: String? = null,
    val labOrderId: String? = null,
    val fileName: String = "",
    val toothNumber: Int? = null,
    val category: String = "General",
    val thumbnailUrl: String? = null,

    @get:PropertyName("xray")
    @set:PropertyName("xray")
    var isXRay: Boolean = false,

    val annotationsJson: String? = null,
    val createdAt: Long = 0,
    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
)

@Serializable
@Entity(
    tableName = "labs",
    indices = [Index("clinicId")]
)
data class LabEntity(
    @PrimaryKey val id: String = IdGenerator.generate("LAB_"),
    val clinicId: String = "",
    val name: String = "",
    val repName: String = "",
    val repPhone: String = "",
    val notes: String = "",
    val isActive: Boolean = true,
    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,
    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,
    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",
    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
)

@Serializable
@Entity(
    tableName = "lab_orders",
    indices = [Index("clinicId"), Index("patientId"), Index("procedureId"), Index("caseId"), Index("visitId"), Index("labId")]
)
data class LabOrderEntity(
    @PrimaryKey val id: String = IdGenerator.lab(),
    val patientId: String = "",
    val patientName: String = "",
    val clinicId: String = "",
    val procedureId: String? = null,
    val caseId: String? = null,
    val visitId: String? = null,
    val labId: String? = null,
    val labName: String = "",
    val labPhone: String = "",
    val workType: String = "",
    val units: Int = 1,
    val cost: Double? = null,
    @ColumnInfo(name = "costPiastres")
    val costPiastres: Long? = null,
    val paidAt: Long? = null,
    val deliveredToPatientAt: Long? = null,

    @get:PropertyName("wasDeductedFromWallet")
    @set:PropertyName("wasDeductedFromWallet")
    var wasDeductedFromWallet: Boolean = false,

    val toothNumbers: String = "",
    val shade: String = "",
    val category: String = "PROSTHETIC",
    val sentDate: Long = 0,
    val expectedDate: Long = 0,
    val receivedDate: Long? = null,
    val deliveredDate: Long? = null,
    val status: String = "SENT",
    val remakeCount: Int = 0,
    val doctorReviewStatus: String = "PENDING",
    val rejectionReason: String? = null,
    val orderImageUrl: String? = null,
    val prosthesisImageUrl: String? = null,
    val preInsertionImageUrl: String? = null,
    val postInsertionImageUrl: String? = null,
    val resultImageUrl: String? = null,
    val returnReason: String? = null,
    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null,
    val prescriptionSnapshotJson: String? = null,
    val material: String? = null,
    val notes: String? = null
)

@Serializable
@Entity(
    tableName = "lab_order_history",
    indices = [
        Index("labOrderId"),
        Index("clinicId")
    ]
)
data class LabOrderHistoryEntity(
    @PrimaryKey val id: String = IdGenerator.generate("LOH_"),
    val labOrderId: String = "",
    val clinicId: String = "",
    val eventType: String = "",
    val fieldChanged: String? = null,
    val oldValue: String? = null,
    val newValue: String? = null,
    val cycleNumber: Int = 0,
    val actorId: String = "",
    val actorName: String = "",
    val timestamp: Long = 0,
    val notes: String? = null
)

@Serializable
@Entity(
    tableName = "lab_order_visits",
    primaryKeys = ["labOrderId", "visitId"],
    indices = [
        Index("visitId")
    ]
)
data class LabOrderVisitEntity(
    val labOrderId: String = "",
    val visitId: String = ""
)

@Serializable
@Entity(tableName = "note_templates")
data class NoteTemplateEntity(
    @PrimaryKey val id: String = IdGenerator.generate("TMP_"),
    val title: String = "",
    val content: String = "",
    val category: String = "General",
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
)

@Serializable
@Entity(tableName = "memos")
data class MemoEntity(
    @PrimaryKey val id: String = IdGenerator.memo(),
    val content: String = "",
    val doctorId: String = "",
    val timestamp: Long = 0,
    var lastModifiedBy: String = "",
    var generation: Int = 0,
    var updatedAt: Long = 0,
    var version: Long = 0,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val replaySequence: Long = 0,
    val ingestionSequence: Long = 0,

    val logicalClock: Long = 0,
    val sourceDeviceId: String = "",

    val sourceLegacyId: String? = null,
    val reconstructionBatchId: String? = null,
    val reconstructedAt: Long? = null
)

data class PatientLastVisit(
    val patientId: String,
    val lastVisitDate: Long
)

@Serializable
@Entity(
    tableName = "treatment_recommendations",
    indices = [
        Index("clinicId"),
        Index("patientId"),
        Index("status")
    ]
)
data class TreatmentRecommendationEntity(
    @PrimaryKey val id: String = IdGenerator.recommendation(),
    val clinicId: String = "",
    val patientId: String = "",
    val toothNumber: Int? = null,
    val targetTeethJson: String? = null,
    val procedureType: ProcedureType = ProcedureType.FILLING,
    val status: TreatmentRecommendationStatus = TreatmentRecommendationStatus.RECOMMENDED,
    val notes: String = "",
    val recommendedAt: Long = 0,
    var updatedAt: Long = 0,
    var version: Long = 1L,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val logicalClock: Long = 0,
    val replaySequence: Long = 0,
    val sourceDeviceId: String = ""
)

@Serializable
@Entity(
    tableName = "treatment_cases",
    indices = [
        Index("clinicId"),
        Index("patientId"),
        Index("status")
    ]
)
data class TreatmentCaseEntity(
    @PrimaryKey val id: String = IdGenerator.case(),
    val clinicId: String = "",
    val patientId: String = "",
    val toothNumber: Int? = null,
    val targetTeethJson: String? = null,
    val procedureType: ProcedureType = ProcedureType.FILLING,
    val recommendationId: String? = null,
    val status: TreatmentCaseStatus = TreatmentCaseStatus.IN_PROGRESS,
    val startedAt: Long = 0,
    val completedAt: Long? = null,
    var updatedAt: Long = 0,
    var version: Long = 1L,
    var isDeleted: Boolean = false,
    var deletedAt: Long? = null,
    var deletedBy: String? = null,

    val logicalClock: Long = 0,
    val replaySequence: Long = 0,
    val sourceDeviceId: String = ""
)
