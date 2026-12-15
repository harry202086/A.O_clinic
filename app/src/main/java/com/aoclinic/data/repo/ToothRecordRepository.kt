package com.aoclinic.data.repo

import com.aoclinic.data.db.ToothRecordDao
import com.aoclinic.data.db.ToothRecordEntity
import com.aoclinic.domain.ProcedureType
import com.aoclinic.system.SessionManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class ToothRecordRepository @Inject constructor(
    private val toothDao: ToothRecordDao,
    private val sessionManager: SessionManager
) {
    fun toothRecordsFlow(visitId: String): Flow<List<ToothRecordEntity>> = toothDao.records(visitId)

    fun allToothRecordsFlow(clinicId: String): Flow<List<ToothRecordEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized && session.activeClinicId == clinicId) toothDao.allRecordsFlow(clinicId)
        else flowOf(emptyList())
    }

    fun allToothRecordsFlow(): Flow<List<ToothRecordEntity>> = sessionManager.session.flatMapLatest { session ->
        if (session.isAuthorized) toothDao.allRecordsFlow(session.activeClinicId)
        else flowOf(emptyList())
    }

    fun recordsForDateFlow(startOfDay: Long, endOfDay: Long): Flow<List<ToothRecordEntity>> = toothDao.recordsForDate(startOfDay, endOfDay)

    fun allToothRecordsForPatientFlow(patientId: String): Flow<List<ToothRecordEntity>> = toothDao.allRecordsForPatient(patientId)

    fun getActiveCasePatientIds(clinicId: String): Flow<List<String>> = toothDao.getActiveCasePatientIds(clinicId)

    suspend fun getAllToothRecordsOnce(): List<ToothRecordEntity> = toothDao.getAllOnce()

    suspend fun getToothRecordByIdOnce(id: String): ToothRecordEntity? = toothDao.getByIdOnce(id)

    suspend fun getToothRecordByVisitToothAndType(visitId: String, toothNumber: Int, type: ProcedureType): ToothRecordEntity? =
        toothDao.getByVisitToothAndType(visitId, toothNumber, type)

    suspend fun getOngoingToothRecord(patientId: String, clinicId: String, toothNumber: Int, type: ProcedureType): ToothRecordEntity? =
        toothDao.getOngoingByPatientToothAndType(patientId, clinicId, toothNumber, type)

    suspend fun getLatestForPatientToothAndType(patientId: String, toothNumber: Int, procedureType: ProcedureType): ToothRecordEntity? =
        toothDao.getLatestForPatientToothAndType(patientId, toothNumber, procedureType)
}
