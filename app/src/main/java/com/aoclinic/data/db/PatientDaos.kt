package com.aoclinic.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Suppress("DEPRECATION_ERROR")
@Dao
interface PatientDao {
    @Query("SELECT * FROM patients WHERE (name LIKE '%' || :q || '%' OR phone LIKE '%' || :q || '%' OR tags LIKE '%' || :q || '%') AND isDeleted = 0 AND clinicId = :clinicId ORDER BY createdAt DESC")
    fun search(q: String, clinicId: String): Flow<List<PatientEntity>>
    
    @Query("SELECT * FROM patients WHERE isDeleted = 0 AND clinicId = :clinicId ORDER BY createdAt DESC")
    fun all(clinicId: String): Flow<List<PatientEntity>>

    @Query("SELECT * FROM patients WHERE clinicId = :clinicId AND isDeleted = 1 ORDER BY deletedAt DESC")
    fun archivedFlow(clinicId: String): Flow<List<PatientEntity>>

    @Query("SELECT id, name FROM patients WHERE isDeleted = 0 AND clinicId = :clinicId")
    fun getAllNamesFlow(clinicId: String): Flow<List<PatientNameProjection>>

    @Query("SELECT * FROM patients WHERE id = :id AND clinicId = :clinicId AND isDeleted = 0 LIMIT 1")
    fun get(clinicId: String, id: String): Flow<PatientEntity?>
    
    @Query("SELECT * FROM patients WHERE id = :id AND clinicId = :clinicId AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): PatientEntity?

    @Query("SELECT * FROM patients WHERE id = :id AND clinicId = :clinicId LIMIT 1")
    suspend fun getAnyByIdOnce(clinicId: String, id: String): PatientEntity?

    @Query("SELECT * FROM patients WHERE familyId = :fId AND clinicId = :clinicId AND isDeleted = 0")
    fun getFamilyMembers(clinicId: String, fId: String): Flow<List<PatientEntity>>

    @Query("SELECT * FROM patients WHERE isDeleted = 0 AND clinicId = :clinicId")
    suspend fun getAllOnce(clinicId: String): List<PatientEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(p: PatientEntity): Long

    @Query("SELECT * FROM patients WHERE updatedAt > :since AND clinicId = :clinicId")
    suspend fun getAllUpdatedSince(clinicId: String, since: Long): List<PatientEntity>

    @Query("DELETE FROM patients WHERE id = :id AND clinicId = :clinicId")
    suspend fun deleteById(clinicId: String, id: String)

    @Query("DELETE FROM patients WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("SELECT COUNT(*) FROM patients WHERE clinicId = :clinicId")
    suspend fun count(clinicId: String): Int

    @Query("SELECT COUNT(*) FROM patients WHERE createdAt >= :since AND (createdAt < :until OR :until IS NULL) AND isDeleted = 0 AND clinicId = :clinicId")
    fun countNewPatients(clinicId: String, since: Long, until: Long?): Flow<Int>

    @Query("SELECT COUNT(*) FROM patients WHERE clinicId = :clinicId AND isDeleted = 0")
    fun countTotalPatientsFlow(clinicId: String): Flow<Int>
}

@Dao
interface AppointmentDao {
    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND isDeleted = 0 AND id != :excludeId AND contactStatus NOT IN ('CANCELLED','NO_SHOW') AND date < :endAt AND date + (CASE WHEN durationMinutes > 0 THEN durationMinutes ELSE :fallbackMinutes END) * 60000 > :startAt ORDER BY date ASC")
    suspend fun overlapping(clinicId: String, startAt: Long, endAt: Long, excludeId: String, fallbackMinutes: Int): List<AppointmentEntity>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND date >= :startOfDay AND date < :endOfDay AND contactStatus IN ('ARRIVED', 'SEATED') AND isDeleted = 0 ORDER BY COALESCE(arrivedAt, date) ASC")
    fun waitingRoomQueue(clinicId: String, startOfDay: Long, endOfDay: Long): Flow<List<AppointmentEntity>>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY date ASC")
    fun all(clinicId: String): Flow<List<AppointmentEntity>>
    
    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND date >= :startOfDay AND date < :endOfTomorrow AND isDeleted = 0 ORDER BY date ASC")
    fun todayAndTomorrow(clinicId: String, startOfDay: Long, endOfTomorrow: Long): Flow<List<AppointmentEntity>>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND date >= :start AND date < :end AND isDeleted = 0 ORDER BY date ASC")
    fun forMonth(clinicId: String, start: Long, end: Long): Flow<List<AppointmentEntity>>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND patientId = :patientId AND date >= :since AND isDeleted = 0 ORDER BY date ASC LIMIT 10")
    fun upcomingForPatient(clinicId: String, patientId: String, since: Long): Flow<List<AppointmentEntity>>

    @Query("SELECT * FROM appointments WHERE date >= :since AND isDeleted = 0 ORDER BY date ASC")
    fun allUpcoming(since: Long): Flow<List<AppointmentEntity>> = allUpcoming("DEFAULT_CLINIC", since)

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND date >= :since AND isDeleted = 0 ORDER BY date ASC")
    fun allUpcoming(clinicId: String, since: Long): Flow<List<AppointmentEntity>>

    @Query("SELECT * FROM appointments WHERE patientId = :patientId AND isDeleted = 0 ORDER BY date DESC")
    fun forPatientFlow(patientId: String): Flow<List<AppointmentEntity>>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY date DESC")
    fun forPatientFlow(clinicId: String, patientId: String): Flow<List<AppointmentEntity>>
    
    @Query("SELECT * FROM appointments WHERE patientId = :patientId AND isDeleted = 0")
    suspend fun forPatientOnce(patientId: String): List<AppointmentEntity> = forPatientOnce("DEFAULT_CLINIC", patientId)

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0")
    suspend fun forPatientOnce(clinicId: String, patientId: String): List<AppointmentEntity>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun forPatientAnyOnce(clinicId: String, patientId: String): List<AppointmentEntity>
    
    @Query("SELECT * FROM appointments WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(id: String): AppointmentEntity?

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): AppointmentEntity?

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getAnyByIdOnce(clinicId: String, id: String): AppointmentEntity?

    @Query("SELECT * FROM appointments WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<AppointmentEntity> = getAllOnce("DEFAULT_CLINIC")

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND isDeleted = 0")
    suspend fun getAllOnce(clinicId: String): List<AppointmentEntity>

    @Query("SELECT * FROM appointments WHERE updatedAt > :since")
    suspend fun getAllUpdatedSince(since: Long): List<AppointmentEntity>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND updatedAt > :since")
    suspend fun getAllUpdatedSince(clinicId: String, since: Long): List<AppointmentEntity>

    @Query("SELECT * FROM appointments WHERE date >= :start AND date < :end AND isDeleted = 0 ORDER BY date ASC")
    suspend fun getByDateRangeOnce(start: Long, end: Long): List<AppointmentEntity>

    @Query("SELECT * FROM appointments WHERE clinicId = :clinicId AND date >= :start AND date < :end AND isDeleted = 0 ORDER BY date ASC")
    suspend fun getByDateRangeOnce(clinicId: String, start: Long, end: Long): List<AppointmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(a: AppointmentEntity): Long

    @Query("DELETE FROM appointments WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM appointments WHERE clinicId = :clinicId AND id = :id")
    suspend fun delete(clinicId: String, id: String)

    @Query("DELETE FROM appointments WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM appointments")
    suspend fun deleteAll()
}

@Dao
interface MedicalReportDao {
    @Query("SELECT * FROM medical_reports WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY date DESC")
    fun forPatient(clinicId: String, patientId: String): Flow<List<MedicalReportEntity>>

    @Query("SELECT * FROM medical_reports WHERE clinicId = :clinicId AND isDeleted = 0")
    suspend fun getAllOnce(clinicId: String): List<MedicalReportEntity>

    @Query("SELECT * FROM medical_reports WHERE clinicId = :clinicId AND updatedAt > :since")
    suspend fun getAllUpdatedSince(clinicId: String, since: Long): List<MedicalReportEntity>

    @Query("SELECT * FROM medical_reports WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): MedicalReportEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(report: MedicalReportEntity)

    @Query("DELETE FROM medical_reports WHERE clinicId = :clinicId AND id = :id")
    suspend fun delete(clinicId: String, id: String)

    @Query("DELETE FROM medical_reports WHERE clinicId = :clinicId AND patientId = :pId")
    suspend fun deleteByPatientId(clinicId: String, pId: String)

    @Query("DELETE FROM medical_reports WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)
}

@Dao
interface DrugDao {
    @Query("SELECT * FROM drug_memory ORDER BY lastUsed DESC")
    fun allDrugsFlow(): Flow<List<DrugEntity>>
    @Query("SELECT * FROM drug_memory")
    suspend fun getAllOnce(): List<DrugEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(drug: DrugEntity)
    @Query("UPDATE drug_memory SET lastUsed = :time WHERE name = :name")
    suspend fun updateLastUsed(name: String, time: Long)
    @Query("DELETE FROM drug_memory")
    suspend fun deleteAll()
}

@Dao
interface MedicalHistoryMemoryDao {
    @Query("SELECT * FROM medical_history_memory ORDER BY lastUsed DESC")
    fun all(): Flow<List<MedicalHistoryMemoryEntity>>
    
    @Query("SELECT * FROM medical_history_memory WHERE condition = :q LIMIT 1")
    suspend fun getCondition(q: String): MedicalHistoryMemoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MedicalHistoryMemoryEntity)

    @Query("UPDATE medical_history_memory SET lastUsed = :time WHERE condition = :condition")
    suspend fun updateLastUsed(condition: String, time: Long)

    @Query("DELETE FROM medical_history_memory")
    suspend fun deleteAll()
}
