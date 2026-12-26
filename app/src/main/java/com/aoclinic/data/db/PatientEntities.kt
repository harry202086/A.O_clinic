package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.system.IdGenerator
import kotlinx.serialization.Serializable
import kotlinx.serialization.Contextual
import com.google.firebase.firestore.PropertyName

@Serializable
@Entity(tableName = "patients")
data class PatientEntity(
    @PrimaryKey var id: String = IdGenerator.patient(),
    var clinicId: String = "",
    var name: String = "",
    var age: Int = 0,
    var phone: String = "",
    var phone2: String? = null,
    var phoneOwner: String = "PATIENT",
    var notes: String? = null,
    var ageMonths: Int? = null,
    var medicalHistory: String = "",
    var address: String = "",
    var assignedDoctorId: String = "",

    @get:PropertyName("transferred")
    @set:PropertyName("transferred")
    var isTransferred: Boolean = false,

    var createdAt: Long = 0,
    var gender: String = "Male",
    var tags: String = "",
    var chronicMeds: String = "",
    var surgicalHistory: String = "",
    var forbiddenDrugs: String = "",

    @get:PropertyName("hasHeartDisease")
    @set:PropertyName("hasHeartDisease")
    var hasHeartDisease: Boolean = false,

    @get:PropertyName("hasAllergy")
    @set:PropertyName("hasAllergy")
    var hasAllergy: Boolean = false,

    @get:PropertyName("onBloodThinners")
    @set:PropertyName("onBloodThinners")
    var isOnBloodThinners: Boolean = false,

    @get:PropertyName("hasDiabetes")
    @set:PropertyName("hasDiabetes")
    var hasDiabetes: Boolean = false,

    @get:PropertyName("hasHepatitis")
    @set:PropertyName("hasHepatitis")
    var hasHepatitis: Boolean = false,

    @get:PropertyName("hasPregnancy")
    @set:PropertyName("hasPregnancy")
    var hasPregnancy: Boolean = false,

    var otherChronicConditions: String = "",
    var familyId: String? = null,
    var familyRole: String? = null,

    var hasActiveCase: Boolean = false,

    var lastVisitDate: Long = 0,
    var syncStatus: String = "SYNCED",
    var lastModifiedBy: String = "",
    var financialFingerprint: String = "",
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

data class PatientNameProjection(
    val id: String,
    val name: String
)

@Serializable
@Entity(
    tableName = "appointments",
    indices = [Index("clinicId"), Index("patientId"), Index("date"), Index("procedureId")]
)
data class AppointmentEntity(
    @PrimaryKey var id: String = IdGenerator.appointment(),
    var clinicId: String = "",
    var patientId: String = "",
    var patientName: String = "",
    var date: Long = 0,
    var arrivedAt: Long? = null,
    var seatedAt: Long? = null,
    var nextStep: String = "",
    var notes: String = "",

    @ColumnInfo(defaultValue = "30")
    var durationMinutes: Int = 30,
    var procedureId: String? = null,

    var contactStatus: String = "PENDING",
    var cancelReason: String? = null,

    @get:PropertyName("isCompleted")
    @set:PropertyName("isCompleted")
    var isCompleted: Boolean = false,

    @ColumnInfo(name = "completed")
    @get:PropertyName("completed")
    @set:PropertyName("completed")
    var legacyCompleted: Boolean = false,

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
    tableName = "medical_reports",
    indices = [Index("clinicId"), Index("patientId")]
)
data class MedicalReportEntity(
    @PrimaryKey val id: String = IdGenerator.report(),
    var clinicId: String = "",
    val patientId: String = "",
    val title: String = "",
    val content: String = "",
    val date: Long = 0,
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
@Entity(tableName = "drug_memory")
data class DrugEntity(
    @PrimaryKey val name: String = "",
    val lastUsed: Long = 0
)

@Serializable
@Entity(tableName = "medical_history_memory")
data class MedicalHistoryMemoryEntity(
    @PrimaryKey val condition: String = "",
    val lastUsed: Long = 0
)
