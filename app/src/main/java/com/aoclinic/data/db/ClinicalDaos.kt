package com.aoclinic.data.db

import androidx.room.*
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.ProcedureStat
import kotlinx.coroutines.flow.Flow

@Suppress("DEPRECATION_ERROR")
@Dao
interface VisitDao {
    @Query("SELECT * FROM visits WHERE patientId = :patientId AND isDeleted = 0 ORDER BY visitDate DESC")
    fun visits(patientId: String): Flow<List<VisitEntity>>
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY visitDate DESC")
    fun visitsForPatientInClinic(clinicId: String, patientId: String): Flow<List<VisitEntity>>
    @Query("SELECT * FROM visits WHERE isDeleted = 0 AND clinicId = :clinicId ORDER BY visitDate DESC")
    fun allVisitsFlow(clinicId: String): Flow<List<VisitEntity>>
    @Query("SELECT * FROM visits WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<VisitEntity>
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND isDeleted = 0")
    suspend fun getAllOnce(clinicId: String): List<VisitEntity>

    @Query("SELECT * FROM visits WHERE updatedAt > :since")
    suspend fun getAllUpdatedSince(since: Long): List<VisitEntity>

    @Query("SELECT * FROM visits WHERE patientId = :patientId AND isDeleted = 0 ORDER BY visitDate DESC")
    suspend fun getByPatientIdOnce(patientId: String): List<VisitEntity>
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY visitDate DESC")
    suspend fun getByPatientIdOnce(clinicId: String, patientId: String): List<VisitEntity>
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND patientId = :patientId")
    suspend fun getByPatientIdAnyOnce(clinicId: String, patientId: String): List<VisitEntity>
    @Query("SELECT * FROM visits WHERE visitDate >= :since AND isDeleted = 0 ORDER BY visitDate DESC")
    suspend fun getVisitsSince(since: Long): List<VisitEntity>
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND visitDate >= :since AND isDeleted = 0 ORDER BY visitDate DESC")
    suspend fun getVisitsSince(clinicId: String, since: Long): List<VisitEntity>
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(v: VisitEntity): Long
    @Query("SELECT * FROM visits WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(id: String): VisitEntity?
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): VisitEntity?

    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND objectiveId = :appointmentId AND isClosed = 0 AND isDeleted = 0 LIMIT 1")
    suspend fun getOpenVisitForAppointmentOnce(clinicId: String, appointmentId: String): VisitEntity?
    @Query("SELECT * FROM visits WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getById(id: String): VisitEntity?
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getById(clinicId: String, id: String): VisitEntity?
    @Query("SELECT * FROM visits WHERE id = :id AND isDeleted = 0 LIMIT 1")
    fun observeById(id: String): Flow<VisitEntity?>
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    fun observeById(clinicId: String, id: String): Flow<VisitEntity?>
    @Query("SELECT * FROM visits WHERE visitDate >= :startOfDay AND visitDate < :endOfDay AND isDeleted = 0")
    fun visitsForDate(startOfDay: Long, endOfDay: Long): Flow<List<VisitEntity>>
    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND visitDate >= :startOfDay AND visitDate < :endOfDay AND isDeleted = 0")
    fun visitsForDate(clinicId: String, startOfDay: Long, endOfDay: Long): Flow<List<VisitEntity>>

    @Query("""
        SELECT patientId, MAX(visitDate) AS lastVisitDate 
        FROM visits 
        WHERE clinicId = :clinicId AND isDeleted = 0 
        GROUP BY patientId
    """)
    fun getPatientLastVisits(clinicId: String): Flow<List<PatientLastVisit>>

    @Query("DELETE FROM visits WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT COUNT(*) FROM visits WHERE clinicId = :clinicId AND visitDate >= :start AND visitDate < :end AND isDeleted = 0")
    fun countEncountersFlow(clinicId: String, start: Long, end: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT patientId) FROM visits WHERE clinicId = :clinicId AND visitDate >= :start AND visitDate < :end AND isDeleted = 0")
    fun countActivePatientsFlow(clinicId: String, start: Long, end: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT v1.patientId) FROM visits v1 WHERE v1.clinicId = :clinicId AND v1.visitDate >= :start AND v1.visitDate < :end AND v1.isDeleted = 0 AND EXISTS (SELECT 1 FROM visits v2 WHERE v2.clinicId = :clinicId AND v2.patientId = v1.patientId AND v2.visitDate < :start AND v2.isDeleted = 0)")
    fun countReturningPatientsFlow(clinicId: String, start: Long, end: Long): Flow<Int>

    @Query("SELECT * FROM visits WHERE clinicId = :clinicId AND visitDate >= :start AND visitDate < :end AND isDeleted = 0 ORDER BY visitDate ASC")
    fun getVisitsForPeriodFlow(clinicId: String, start: Long, end: Long): Flow<List<VisitEntity>>
    @Query("DELETE FROM visits WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)
    @Query("DELETE FROM visits")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM visits WHERE visitDate >= :since AND (visitDate < :until OR :until IS NULL) AND isDeleted = 0 AND clinicId = :clinicId")
    fun countVisits(clinicId: String, since: Long, until: Long?): Flow<Int>
}

@Suppress("DEPRECATION_ERROR")
@Dao
interface ToothRecordDao {
    @Query("SELECT * FROM tooth_records WHERE visitId = :visitId AND isDeleted = 0")
    fun records(visitId: String): Flow<List<ToothRecordEntity>>

    @Query("SELECT * FROM tooth_records WHERE clinicId = :clinicId AND isDeleted = 0")
    fun allRecordsFlow(clinicId: String): Flow<List<ToothRecordEntity>>

    @Query("SELECT * FROM tooth_records WHERE clinicId = :clinicId AND visitId IN (SELECT id FROM visits WHERE patientId = :patientId)")
    suspend fun forPatientAnyOnce(clinicId: String, patientId: String): List<ToothRecordEntity>

    @Query("SELECT * FROM tooth_records WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<ToothRecordEntity>

    @Query("SELECT * FROM tooth_records WHERE updatedAt > :since")
    suspend fun getAllUpdatedSince(since: Long): List<ToothRecordEntity>

    @Query("SELECT * FROM tooth_records WHERE visitId = :visitId AND isDeleted = 0")
    suspend fun getByVisitIdOnce(visitId: String): List<ToothRecordEntity>

    @Upsert
    suspend fun upsert(r: ToothRecordEntity): Long

    @Query("SELECT * FROM tooth_records WHERE visitId = :visitId AND toothNumber = :toothNumber AND procedureType = :type AND isDeleted = 0 LIMIT 1")
    suspend fun getByVisitToothAndType(visitId: String, toothNumber: Int, type: ProcedureType): ToothRecordEntity?

    @Query("""
        SELECT tr.* FROM tooth_records tr
        INNER JOIN visits v ON tr.visitId = v.id
        WHERE v.patientId = :patientId
          AND v.clinicId = :clinicId
          AND tr.toothNumber = :toothNumber
          AND tr.procedureType = :type
          AND tr.isDeleted = 0
          AND tr.status IN ('ACTIVE', 'COMPLETED')
        ORDER BY tr.updatedAt DESC
        LIMIT 1
    """)
    suspend fun getOngoingByPatientToothAndType(
        patientId: String,
        clinicId: String,
        toothNumber: Int,
        type: ProcedureType
    ): ToothRecordEntity?

    @Query("""
        SELECT tr.* FROM tooth_records tr
        INNER JOIN visits v ON tr.visitId = v.id
        WHERE v.patientId = :patientId
          AND tr.toothNumber = :toothNumber
          AND tr.procedureType = :procedureType
          AND tr.isDeleted = 0 AND v.isDeleted = 0
        ORDER BY tr.updatedAt DESC
        LIMIT 1
    """)
    suspend fun getLatestForPatientToothAndType(
        patientId: String,
        toothNumber: Int,
        procedureType: ProcedureType
    ): ToothRecordEntity?

    @Query("SELECT tr.* FROM tooth_records tr INNER JOIN visits v ON tr.visitId = v.id WHERE v.patientId = :patientId AND tr.isDeleted = 0 AND v.isDeleted = 0 ORDER BY tr.updatedAt DESC")
    fun allRecordsForPatient(patientId: String): Flow<List<ToothRecordEntity>>

    @Query("""
        SELECT DISTINCT v.patientId
        FROM tooth_records tr
        INNER JOIN visits v ON tr.visitId = v.id
        WHERE v.clinicId = :clinicId AND tr.status = 'ACTIVE' 
        AND tr.isDeleted = 0 AND v.isDeleted = 0
    """)
    fun getActiveCasePatientIds(clinicId: String): Flow<List<String>>
    
    @Query("DELETE FROM tooth_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM tooth_records WHERE caseId = :caseId AND isDeleted = 0")
    suspend fun getByCaseIdOnce(caseId: String): List<ToothRecordEntity>

    @Query("SELECT * FROM tooth_records WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(id: String): ToothRecordEntity?
    
    @Query("""
        SELECT DISTINCT tr.* FROM tooth_records tr
        INNER JOIN visits v ON tr.visitId = v.id
        WHERE v.visitDate >= :startOfDay AND v.visitDate < :endOfDay AND tr.isDeleted = 0 AND v.isDeleted = 0
    """)
    fun recordsForDate(startOfDay: Long, endOfDay: Long): Flow<List<ToothRecordEntity>>

    @Query("DELETE FROM tooth_records WHERE visitId = :vId")
    suspend fun deleteByVisitId(vId: String)

    @Query("DELETE FROM tooth_records WHERE visitId IN (SELECT id FROM visits WHERE clinicId = :clinicId)")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM tooth_records")
    suspend fun deleteAll()

    @Query("""
        SELECT procedureType as name, COUNT(*) as count, SUM(cost) as totalRevenue, 0.0 as percentage
        FROM tooth_records
        WHERE creationTimestamp >= :since AND (creationTimestamp < :until OR :until IS NULL) AND isDeleted = 0 AND clinicId = :clinicId
        GROUP BY procedureType
    """)
    fun getProcedureStats(clinicId: String, since: Long, until: Long?): Flow<List<ProcedureStat>>

    @Query("SELECT toothNumber, COUNT(*) as count FROM tooth_records WHERE clinicId = :clinicId AND creationTimestamp >= :start AND creationTimestamp < :end AND isDeleted = 0 GROUP BY toothNumber ORDER BY count DESC")
    fun getProceduresByToothFlow(clinicId: String, start: Long, end: Long): Flow<List<ToothCountDto>>

    @Query("SELECT * FROM tooth_records WHERE clinicId = :clinicId AND creationTimestamp >= :start AND creationTimestamp < :end AND isDeleted = 0 ORDER BY creationTimestamp ASC")
    fun getProceduresForPeriodFlow(clinicId: String, start: Long, end: Long): Flow<List<ToothRecordEntity>>

    @Query("""
        SELECT DISTINCT v.patientId as patientId, tr.toothNumber as toothNumber
        FROM tooth_records tr
        INNER JOIN visits v ON tr.visitId = v.id
        WHERE tr.clinicId = :clinicId 
          AND tr.creationTimestamp >= :start 
          AND tr.creationTimestamp < :end 
          AND tr.isDeleted = 0 
          AND v.isDeleted = 0
    """)
    fun getPatientToothActivityForPeriodFlow(clinicId: String, start: Long, end: Long): Flow<List<PatientToothActivityDto>>

    @Query("SELECT tr.* FROM tooth_records tr INNER JOIN visits v ON tr.visitId = v.id WHERE v.clinicId = :clinicId AND v.patientId = :patientId AND tr.procedureType = :type AND tr.isDeleted = 0 AND v.isDeleted = 0 ORDER BY tr.creationTimestamp DESC LIMIT 50")
    suspend fun getByPatientAndTypeOnce(clinicId: String, patientId: String, type: ProcedureType): List<ToothRecordEntity>
}

@Dao
interface LabOrderDao {
    @Query("SELECT * FROM lab_orders WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY sentDate DESC")
    fun labOrdersForPatient(clinicId: String, patientId: String): Flow<List<LabOrderEntity>>

    @Query("SELECT * FROM lab_orders WHERE clinicId = :clinicId AND procedureId = :procedureId AND isDeleted = 0")
    suspend fun labOrdersForProcedureOnce(clinicId: String, procedureId: String): List<LabOrderEntity>

    @Query("SELECT * FROM lab_orders WHERE patientId = :patientId AND isDeleted = 0")
    fun forPatient(patientId: String): Flow<List<LabOrderEntity>>

    @Query("SELECT * FROM lab_orders WHERE patientId = :patientId AND isDeleted = 0")
    suspend fun forPatientOnce(patientId: String): List<LabOrderEntity>

    @Query("SELECT * FROM lab_orders WHERE patientId = :patientId")
    suspend fun forPatientAnyOnce(patientId: String): List<LabOrderEntity>

    @Query("SELECT * FROM lab_orders WHERE isDeleted = 0 ORDER BY sentDate DESC")
    fun allFlow(): Flow<List<LabOrderEntity>>

    @Query("SELECT * FROM lab_orders WHERE isDeleted = 0 AND clinicId = :clinicId ORDER BY sentDate DESC")
    fun allFlowForClinic(clinicId: String): Flow<List<LabOrderEntity>>

    @Query("SELECT * FROM lab_orders WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(id: String): LabOrderEntity?

    @Query("SELECT * FROM lab_orders WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getAnyByIdOnce(clinicId: String, id: String): LabOrderEntity?

    @Query("SELECT * FROM lab_orders WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<LabOrderEntity>

    @Query("SELECT * FROM lab_orders WHERE updatedAt > :since")
    suspend fun getAllUpdatedSince(since: Long): List<LabOrderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(order: LabOrderEntity): Long

    @Query("DELETE FROM lab_orders WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM lab_orders WHERE patientId = :pId")
    suspend fun deleteByPatientId(pId: String)

    @Query("DELETE FROM lab_orders WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM lab_orders")
    suspend fun deleteAll()
}

@Dao
interface MediaDao {
    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND visitId = :visitId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun mediaForVisit(clinicId: String, visitId: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND (patientId = :patientId OR (visitId IN (SELECT id FROM visits WHERE patientId = :patientId AND isDeleted = 0))) AND isDeleted = 0 ORDER BY createdAt DESC")
    fun allMediaForPatient(clinicId: String, patientId: String): Flow<List<MediaEntity>>
    
    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND (patientId = :patientId OR (visitId IN (SELECT id FROM visits WHERE patientId = :patientId AND isDeleted = 0))) AND isDeleted = 0 ORDER BY createdAt DESC")
    suspend fun getByPatientIdOnce(clinicId: String, patientId: String): List<MediaEntity>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND patientId = :patientId AND procedureId IN (:procedureIds)")
    suspend fun getByProcedureIdsOnce(clinicId: String, patientId: String, procedureIds: List<String>): List<MediaEntity>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND (patientId = :patientId OR (visitId IN (SELECT id FROM visits WHERE patientId = :patientId))) ORDER BY createdAt DESC")
    suspend fun getByPatientIdAnyOnce(clinicId: String, patientId: String): List<MediaEntity>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND procedureId = :procedureId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun mediaForProcedure(clinicId: String, procedureId: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND caseId = :caseId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun mediaForCase(clinicId: String, caseId: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND labOrderId = :labOrderId AND isDeleted = 0 ORDER BY createdAt DESC")
    fun mediaForLabOrder(clinicId: String, labOrderId: String): Flow<List<MediaEntity>>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND isDeleted = 0")
    suspend fun getAllOnce(clinicId: String): List<MediaEntity>

    @Query("SELECT * FROM media WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<MediaEntity>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND updatedAt > :since")
    suspend fun getAllUpdatedSince(clinicId: String, since: Long): List<MediaEntity>

    @Query("SELECT * FROM media WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getById(clinicId: String, id: String): MediaEntity?

    @Query("SELECT * FROM media WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): MediaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(m: MediaEntity)

    @Query("DELETE FROM media WHERE clinicId = :clinicId AND id = :id")
    suspend fun deleteById(clinicId: String, id: String)

    @Query("DELETE FROM media WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM media WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM media")
    suspend fun deleteAll()
}

@Dao
interface LabOrderHistoryDao {
    @Query("SELECT * FROM lab_order_history WHERE clinicId = :clinicId AND labOrderId = :labOrderId ORDER BY timestamp ASC")
    fun historyForLabOrder(clinicId: String, labOrderId: String): Flow<List<LabOrderHistoryEntity>>

    @Query("SELECT * FROM lab_order_history WHERE labOrderId = :labOrderId ORDER BY timestamp ASC")
    suspend fun getHistoryForLabOrderOnce(labOrderId: String): List<LabOrderHistoryEntity>

    @Query("SELECT * FROM lab_order_history WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: String): LabOrderHistoryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: LabOrderHistoryEntity): Long
}

@Dao
interface LabOrderVisitDao {
    @Query("SELECT visitId FROM lab_order_visits WHERE labOrderId = :labOrderId")
    fun visitsForLabOrder(labOrderId: String): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun linkVisit(link: LabOrderVisitEntity)
}

@Dao
interface NoteTemplateDao {
    @Query("SELECT * FROM note_templates ORDER BY category ASC")
    fun all(): Flow<List<NoteTemplateEntity>>
    @Query("SELECT * FROM note_templates")
    suspend fun getAllOnce(): List<NoteTemplateEntity>

    @Query("SELECT * FROM note_templates WHERE updatedAt > :since")
    suspend fun getAllUpdatedSince(since: Long): List<NoteTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(t: NoteTemplateEntity)
    @Query("DELETE FROM note_templates WHERE id = :id")
    suspend fun delete(id: String)
    @Query("DELETE FROM note_templates")
    suspend fun deleteAll()
}

@Dao
interface MemoDao {
    @Query("SELECT * FROM memos WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun allFlow(): Flow<List<MemoEntity>>

    @Query("SELECT * FROM memos WHERE isDeleted = 0")
    suspend fun getAllOnce(): List<MemoEntity>

    @Query("SELECT * FROM memos WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(id: String): MemoEntity?

    @Query("SELECT * FROM memos WHERE id = :id LIMIT 1")
    suspend fun getAnyByIdOnce(id: String): MemoEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(memo: MemoEntity)

    @Query("DELETE FROM memos WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM memos")
    suspend fun deleteAll()
}

@Dao
interface TreatmentCaseDao {
    @Query("SELECT * FROM treatment_cases WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY startedAt DESC")
    fun casesForPatientFlow(clinicId: String, patientId: String): Flow<List<TreatmentCaseEntity>>

    @Query("SELECT * FROM treatment_cases WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY startedAt DESC")
    fun allCasesFlow(clinicId: String): Flow<List<TreatmentCaseEntity>>

    @Query("SELECT * FROM treatment_cases WHERE clinicId = :clinicId AND startedAt >= :start AND startedAt < :end AND isDeleted = 0 ORDER BY startedAt ASC")
    fun getCasesForPeriodFlow(clinicId: String, start: Long, end: Long): Flow<List<TreatmentCaseEntity>>

    @Query("SELECT * FROM treatment_cases WHERE clinicId = :clinicId AND patientId = :patientId AND status = 'IN_PROGRESS' AND isDeleted = 0")
    suspend fun getActiveCasesForPatientOnce(clinicId: String, patientId: String): List<TreatmentCaseEntity>

    @Query("SELECT * FROM treatment_cases WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): TreatmentCaseEntity?

    @Query("SELECT * FROM treatment_cases WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnceAny(clinicId: String, id: String): TreatmentCaseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(treatmentCase: TreatmentCaseEntity): Long

    @Query("UPDATE treatment_cases SET isDeleted = 1 WHERE id = :id AND clinicId = :clinicId")
    suspend fun markDeleted(clinicId: String, id: String)
}

@Dao
interface TreatmentRecommendationDao {
    @Query("SELECT * FROM treatment_recommendations WHERE clinicId = :clinicId AND patientId = :patientId AND isDeleted = 0 ORDER BY recommendedAt DESC")
    fun recommendationsForPatientFlow(clinicId: String, patientId: String): Flow<List<TreatmentRecommendationEntity>>

    @Query("SELECT * FROM treatment_recommendations WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY recommendedAt DESC")
    fun allRecommendationsFlow(clinicId: String): Flow<List<TreatmentRecommendationEntity>>

    @Query("SELECT * FROM treatment_recommendations WHERE clinicId = :clinicId AND recommendedAt >= :start AND recommendedAt < :end AND isDeleted = 0 ORDER BY recommendedAt ASC")
    fun getRecommendationsForPeriodFlow(clinicId: String, start: Long, end: Long): Flow<List<TreatmentRecommendationEntity>>

    @Query("SELECT * FROM treatment_recommendations WHERE clinicId = :clinicId AND id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(clinicId: String, id: String): TreatmentRecommendationEntity?

    @Query("SELECT * FROM treatment_recommendations WHERE clinicId = :clinicId AND id = :id LIMIT 1")
    suspend fun getByIdOnceAny(clinicId: String, id: String): TreatmentRecommendationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(recommendation: TreatmentRecommendationEntity): Long

    @Query("UPDATE treatment_recommendations SET isDeleted = 1 WHERE id = :id AND clinicId = :clinicId")
    suspend fun markDeleted(clinicId: String, id: String)
}

@Dao
interface ClinicalProcedureDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(procedure: ClinicalProcedureEntity)

    @Query("SELECT * FROM clinical_procedures WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: String): ClinicalProcedureEntity?

    @Query("SELECT * FROM clinical_procedures")
    suspend fun getAllOnce(): List<ClinicalProcedureEntity>

    @Query("SELECT * FROM clinical_procedures WHERE visitId = :visitId")
    suspend fun getByVisitIdOnce(visitId: String): List<ClinicalProcedureEntity>

    @Query("DELETE FROM clinical_procedures")
    suspend fun deleteAll()
}

@Dao
interface LabDao {
    @Query("SELECT * FROM labs WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY name ASC")
    fun labsForClinic(clinicId: String): Flow<List<LabEntity>>

    @Query("SELECT * FROM labs WHERE clinicId = :clinicId AND isDeleted = 0 ORDER BY name ASC")
    suspend fun labsForClinicOnce(clinicId: String): List<LabEntity>

    @Query("SELECT * FROM labs WHERE id = :id AND isDeleted = 0 LIMIT 1")
    suspend fun getByIdOnce(id: String): LabEntity?

    @Query("SELECT * FROM labs WHERE id = :id LIMIT 1")
    suspend fun getByIdAnyOnce(id: String): LabEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(lab: LabEntity): Long

    @Query("UPDATE labs SET isDeleted = 1, updatedAt = :updatedAt, syncStatus = 'PENDING' WHERE id = :id")
    suspend fun softDelete(id: String, updatedAt: Long)

    @Query("DELETE FROM labs WHERE clinicId = :clinicId")
    suspend fun deleteAllForClinic(clinicId: String)

    @Query("DELETE FROM labs")
    suspend fun deleteAll()
}
