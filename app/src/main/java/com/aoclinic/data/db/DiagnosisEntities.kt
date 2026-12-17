package com.aoclinic.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow
import com.aoclinic.system.IdGenerator

@Entity(
    tableName = "clinic_diagnosis_catalog",
    indices = [Index("clinicId"), Index(value = ["clinicId", "name"], unique = true)]
)
data class ClinicDiagnosisCatalogEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val name: String,
    val category: String, // Pulp, Periapical, Hard Tissues, Periodontium, Other
    val usageCount: Int = 0,
    val isSeeded: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tooth_diagnoses",
    indices = [
        Index("clinicId"),
        Index("patientId"),
        Index("toothNumber"),
        Index(value = ["clinicId", "patientId", "toothNumber", "diagnosisName"], unique = true)
    ]
)
data class ToothDiagnosisEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val patientId: String,
    val toothNumber: Int,
    val diagnosisName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val notes: String? = null,
    val isDeleted: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "diagnosis_procedure_links",
    indices = [Index("clinicId"), Index("diagnosisName"), Index(value = ["clinicId", "diagnosisName", "procedureType"], unique = true)]
)
data class DiagnosisProcedureLinkEntity(
    @PrimaryKey val id: String,
    val clinicId: String,
    val diagnosisName: String,
    val procedureType: String,
    val linkCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface ClinicDiagnosisCatalogDao {
    @Query("SELECT * FROM clinic_diagnosis_catalog WHERE id = :id")
    suspend fun getByIdOnce(id: String): ClinicDiagnosisCatalogEntity?

    @Query("SELECT * FROM clinic_diagnosis_catalog WHERE clinicId = :clinicId ORDER BY usageCount DESC, name ASC")
    fun observeCatalog(clinicId: String): Flow<List<ClinicDiagnosisCatalogEntity>>

    @Query("SELECT * FROM clinic_diagnosis_catalog WHERE clinicId = :clinicId ORDER BY usageCount DESC, name ASC")
    suspend fun getCatalogOnce(clinicId: String): List<ClinicDiagnosisCatalogEntity>

    @Query("SELECT * FROM clinic_diagnosis_catalog WHERE clinicId = :clinicId AND LOWER(name) = LOWER(:name) LIMIT 1")
    suspend fun getByNameOnce(clinicId: String, name: String): ClinicDiagnosisCatalogEntity?

    @Query("SELECT COUNT(*) FROM clinic_diagnosis_catalog WHERE clinicId = :clinicId")
    suspend fun countForClinic(clinicId: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCatalog(items: List<ClinicDiagnosisCatalogEntity>)

    @Query("UPDATE clinic_diagnosis_catalog SET usageCount = usageCount + 1, updatedAt = (strftime('%s','now') * 1000) WHERE clinicId = :clinicId AND name = :name")
    suspend fun incrementUsage(clinicId: String, name: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ClinicDiagnosisCatalogEntity)
}

@Dao
interface ToothDiagnosisDao {
    @Query("SELECT * FROM tooth_diagnoses WHERE id = :id")
    suspend fun getByIdOnce(id: String): ToothDiagnosisEntity?

    @Query("SELECT * FROM tooth_diagnoses WHERE clinicId = :clinicId AND patientId = :patientId AND toothNumber = :toothNumber AND isDeleted = 0")
    fun observeToothDiagnoses(clinicId: String, patientId: String, toothNumber: Int): Flow<List<ToothDiagnosisEntity>>

    @Query("DELETE FROM tooth_diagnoses WHERE clinicId = :clinicId AND patientId = :patientId AND toothNumber = :toothNumber")
    suspend fun deleteToothDiagnoses(clinicId: String, patientId: String, toothNumber: Int)

    @Query("SELECT * FROM tooth_diagnoses WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    suspend fun getPatientDiagnosesOnce(clinicId: String, patientId: String): List<ToothDiagnosisEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ToothDiagnosisEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entity: ToothDiagnosisEntity): Long

    @Query("DELETE FROM tooth_diagnoses WHERE clinicId = :clinicId AND patientId = :patientId AND toothNumber = :toothNumber AND diagnosisName = :diagnosisName")
    suspend fun deleteByToothAndName(clinicId: String, patientId: String, toothNumber: Int, diagnosisName: String)

    @Query("UPDATE tooth_diagnoses SET isDeleted = 1 WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface DiagnosisProcedureLinkDao {
    @Query("SELECT * FROM diagnosis_procedure_links WHERE id = :id")
    suspend fun getByIdOnce(id: String): DiagnosisProcedureLinkEntity?

    @Query("SELECT procedureType FROM diagnosis_procedure_links WHERE clinicId = :clinicId AND diagnosisName = :diagnosisName ORDER BY linkCount DESC LIMIT 1")
    suspend fun getSuggestedProcedureForDiagnosis(clinicId: String, diagnosisName: String): String?

    @Query("SELECT * FROM diagnosis_procedure_links WHERE clinicId = :clinicId AND diagnosisName IN (:diagnosisNames) ORDER BY linkCount DESC, updatedAt DESC LIMIT 1")
    suspend fun getBestLinkForDiagnoses(clinicId: String, diagnosisNames: List<String>): DiagnosisProcedureLinkEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: DiagnosisProcedureLinkEntity)

    @Query("UPDATE diagnosis_procedure_links SET linkCount = linkCount + 1, updatedAt = (strftime('%s','now') * 1000) WHERE clinicId = :clinicId AND diagnosisName = :diagnosisName AND procedureType = :procedureType")
    suspend fun incrementLinkCount(clinicId: String, diagnosisName: String, procedureType: String): Int

    @Transaction
    suspend fun recordLink(clinicId: String, diagnosisName: String, procedureType: String) {
        val updated = incrementLinkCount(clinicId, diagnosisName, procedureType)
        if (updated == 0) {
            upsert(
                DiagnosisProcedureLinkEntity(
                    id = "${clinicId}_${diagnosisName.lowercase().replace(" ", "_")}_${procedureType.lowercase()}",
                    clinicId = clinicId,
                    diagnosisName = diagnosisName,
                    procedureType = procedureType,
                    linkCount = 1
                )
            )
        }
    }
}

fun seedDiagnosesForClinic(clinicId: String): List<ClinicDiagnosisCatalogEntity> {
    val diagnoses = listOf(
        // Pulp
        "Normal pulp" to "Pulp",
        "Reversible pulpitis" to "Pulp",
        "Symptomatic irreversible pulpitis" to "Pulp",
        "Asymptomatic irreversible pulpitis" to "Pulp",
        "Pulp necrosis" to "Pulp",
        "Previously treated" to "Pulp",
        "Previously initiated therapy" to "Pulp",
        // Periapical
        "Normal apical tissues" to "Periapical",
        "Symptomatic apical periodontitis" to "Periapical",
        "Asymptomatic apical periodontitis" to "Periapical",
        "Acute apical abscess" to "Periapical",
        "Chronic apical abscess" to "Periapical",
        "Condensing osteitis" to "Periapical",
        // Hard Tissues
        "Primary caries" to "Hard Tissues",
        "Secondary caries" to "Hard Tissues",
        "Cracked tooth syndrome" to "Hard Tissues",
        "Fractured tooth" to "Hard Tissues",
        "Defective restoration" to "Hard Tissues",
        "Non-carious cervical lesion" to "Hard Tissues",
        "Dentine hypersensitivity" to "Hard Tissues",
        // Periodontium
        "Gingivitis" to "Periodontium",
        "Localized periodontitis" to "Periodontium",
        "Periodontal abscess" to "Periodontium",
        "Perio-endo lesion" to "Periodontium",
        // Other
        "Pericoronitis" to "Other",
        "Impacted tooth" to "Other",
        "Missing tooth" to "Other",
        "Discoloured tooth" to "Other"
    )
    return diagnoses.map { (name, category) ->
        ClinicDiagnosisCatalogEntity(
            id = "${clinicId}_${name.lowercase().replace(" ", "_")}",
            clinicId = clinicId,
            name = name,
            category = category,
            usageCount = 0,
            isSeeded = true
        )
    }
}
