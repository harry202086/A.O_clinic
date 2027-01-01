package com.aoclinic.data.repo

import android.os.SystemClock
import android.util.Log
import com.aoclinic.data.db.*
import com.aoclinic.domain.*
import com.aoclinic.domain.AppResult
import com.aoclinic.domain.AppError
import com.aoclinic.ui.nav.Routes
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.system.SyncManager
import androidx.room.withTransaction
import com.aoclinic.system.AccessPolicy
import com.aoclinic.system.Capability
import com.aoclinic.system.ClockProvider
import com.aoclinic.system.IdGenerator
import com.aoclinic.system.LogicalClockProvider
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncStatus
import dagger.Lazy
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("DEPRECATION_ERROR")
@Singleton
class ClinicalRepository @Inject constructor(
    private val db: AppDatabase,
    private val visitDao: VisitDao,
    private val encounterRepo: EncounterRepository,
    private val toothDao: ToothRecordDao,
    private val mediaDao: MediaDao,
    private val mediaManager: MediaStoreManager,
    private val syncManagerLazy: Lazy<SyncManager>,
    private val clock: ClockProvider,
    private val logicalClockProvider: LogicalClockProvider,
    private val ledgerEngine: LedgerEngine,
    private val appointmentDao: AppointmentDao,
    private val sessionManager: SessionManager,
    private val accessPolicy: AccessPolicy,
    private val labOrderRepository: LabOrderRepository? = null
) {
    var testFailureHook: (() -> Unit)? = null

    private val syncManager: SyncManager get() = syncManagerLazy.get()

    fun visitsFlow(patientId: String): Flow<List<VisitEntity>> = encounterRepo.visitsFlow(patientId)
    
    fun allVisitsFlow(clinicId: String): Flow<List<VisitEntity>> = encounterRepo.allVisitsFlow(clinicId)

    fun allVisitsFlow(): Flow<List<VisitEntity>> = encounterRepo.allVisitsFlow()

    fun getPatientLastVisits(clinicId: String) = encounterRepo.getPatientLastVisits(clinicId)

    fun visitsForDateFlow(startOfDay: Long, endOfDay: Long): Flow<List<VisitEntity>> = encounterRepo.visitsForDateFlow(startOfDay, endOfDay)
    
    suspend fun upsertVisit(v: VisitEntity): AppResult<Unit> {
        return try {
            val session = sessionManager.session.value
            if (!session.isAuthorized || session.activeClinicId.isBlank()) {
                return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
            }
            if (!accessPolicy.can(Capability.VISIT_EDIT, session)) {
                return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.VISIT_EDIT"))
            }
            val now = clock.now()
        
        val sequenced = if (v.replaySequence == 0L) {
            v.copy(
                replaySequence = 0L, 
                logicalClock = logicalClockProvider.nextClock(),
                sourceDeviceId = syncManager.deviceId
            )
        } else {
            v
        }

        val updated = sequenced.copy(
            clinicId = sequenced.clinicId.ifBlank { sessionManager.session.value.activeClinicId },
            visitDate = if (sequenced.visitDate == 0L) now else sequenced.visitDate,
            lastModifiedBy = syncManager.deviceId,
            updatedAt = now,
            version = sequenced.version + 1
        )
        withContext(NonCancellable) {
            db.withTransaction {
                if (!updated.isClosed && updated.status != EncounterStatus.COMPLETED) {
                    val existingInDb = visitDao.getByIdOnce(updated.clinicId, updated.id)
                    if (existingInDb == null) {
                        val existingOpen = visitDao.getByPatientIdOnce(updated.patientId).find {
                            it.clinicId == updated.clinicId && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN && !it.isDeleted && it.id != updated.id
                        }
                        if (existingOpen != null) {
                            throw IllegalStateException("MULTIPLE_OPEN_VISITS: Patient ${updated.patientId} already has open visit ${existingOpen.id}")
                        }
                    }
                }
                val rowId = visitDao.upsert(updated)
                if (rowId != -1L) {
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updated.id,
                            collection = "visits",
                            documentId = updated.id,
                            clinicId = updated.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
        }
        if (updated.id.isNotBlank()) {
            syncManager.pushVisit(updated)
            db.pendingPushDao().updateStatus(updated.id, PendingPushStatus.SYNCED)
        }
        AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert visit failed", e))
        }
    }

    suspend fun upsertVisitLocallyOnly(v: VisitEntity): AppResult<Unit> = try {
        if (!v.isClosed && v.status != EncounterStatus.COMPLETED) {
            val existingInDb = visitDao.getByIdOnce(v.clinicId, v.id)
            if (existingInDb == null) {
                val existingOpen = visitDao.getByPatientIdOnce(v.patientId).find {
                    it.clinicId == v.clinicId && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN && !it.isDeleted && it.id != v.id
                }
                if (existingOpen != null) {
                    throw IllegalStateException("MULTIPLE_OPEN_VISITS: Patient ${v.patientId} already has open visit ${existingOpen.id}")
                }
            }
        }
        visitDao.upsert(v)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local upsert visit failed", e))
    }

    suspend fun deleteVisit(id: String): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        if (!accessPolicy.can(Capability.VISIT_EDIT, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.VISIT_EDIT"))
        }
        return try {
            val visit = visitDao.getByIdOnce(id) ?: return AppResult.Success(Unit)
        val now = clock.now()
        val userId = syncManager.getCurrentUserUid()
        
        withContext(NonCancellable) {
            db.withTransaction {
                val relatedToothRecords = toothDao.getAllOnce().filter { it.visitId == id }
                
                relatedToothRecords.forEach { record ->
                    val updatedRec = record.copy(
                        isDeleted = true,
                        deletedAt = now,
                        deletedBy = userId,
                        updatedAt = now,
                        version = record.version + 1
                    )
                    toothDao.upsert(updatedRec)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updatedRec.id,
                            collection = "tooth_records",
                            documentId = updatedRec.id,
                            clinicId = visit.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = true
                        )
                    )
                    ledgerEngine.reverseEntry("CHG_${record.id}")
                    ledgerEngine.reverseEntry("DSC_${record.id}")
                }

                val relatedMedia = mediaDao.getAllOnce().filter { it.visitId == id }
                relatedMedia.forEach { media ->
                    val updatedMedia = media.copy(
                        isDeleted = true,
                        deletedAt = now,
                        deletedBy = userId,
                        updatedAt = now,
                        version = media.version + 1
                    )
                    mediaDao.upsert(updatedMedia)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = updatedMedia.id,
                            collection = "media",
                            documentId = updatedMedia.id,
                            clinicId = visit.clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = true
                        )
                    )
                }

                val updatedVisit = visit.copy(
                    isDeleted = true,
                    deletedAt = now,
                    deletedBy = userId,
                    updatedAt = now,
                    version = visit.version + 1
                )
                visitDao.upsert(updatedVisit)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = visit.id,
                        collection = "visits",
                        documentId = visit.id,
                        clinicId = visit.clinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = true
                    )
                )

                db.auditLogDao().insert(AuditLogEntity(
                    id = "AUD_${now}_${visit.id}",
                    clinicId = visit.clinicId,
                    doctorId = userId,
                    doctorName = "System Doctor",
                    patientId = visit.patientId,
                    action = AuditActions.SOFT_DELETE_VISIT,
                    entityType = "Visit",
                    entityId = id,
                    timestamp = now
                ))
            }
        }
        
        AppResult.Success(Unit)
        } catch (e: Exception) {
            Log.e("ClinicalRepo", "CRITICAL: Soft delete visit failed for ID $id", e)
            AppResult.Error(AppError.DatabaseError("Soft delete visit failed", e))
        }
    }

    suspend fun deleteVisitLocallyOnly(id: String): AppResult<Unit> = try {
        visitDao.deleteById(id)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local delete visit failed", e))
    }
    
    suspend fun getAllVisitsOnce(): List<VisitEntity> = encounterRepo.getAllVisitsOnce()
    suspend fun getVisitsByPatientOnce(patientId: String): List<VisitEntity> = encounterRepo.getVisitsByPatientOnce(patientId)
    suspend fun getVisitsSinceOnce(since: Long): List<VisitEntity> = encounterRepo.getVisitsSinceOnce(since)
    suspend fun getVisitById(id: String): VisitEntity? = encounterRepo.getVisitById(id)
    fun visitFlow(id: String): Flow<VisitEntity?> = encounterRepo.visitFlow(id)

    suspend fun resolveOrCreateActiveVisit(patientId: String, explicitAppointmentId: String? = null): AppResult<VisitEntity> =
        encounterRepo.resolveOrCreateActiveVisit(patientId, explicitAppointmentId)

    suspend fun saveProcedureWithFinancialConsequence(
        patientId: String,
        explicitVisitId: String? = null,
        explicitAppointmentId: String? = null,
        toothNumber: Int,
        procedureType: ProcedureType,
        status: RecordStatus,
        details: ProcedureDetails,
        cost: Double,
        discount: Double = 0.0,
        snapshotVariant: String = "DEFAULT",
        groupId: String? = null,
        existingRecordId: String? = null,
        doctorId: String = "",
        doctorShare: Double = 0.0,
        labFee: Double = 0.0,
        labOrderId: String? = null,
        selectedCaseId: String? = null,
        forceNewCase: Boolean = false
    ): AppResult<Pair<VisitEntity, ToothRecordEntity>> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        val isEdit = !existingRecordId.isNullOrBlank()
        val requiredProcCapability = if (isEdit) Capability.PROCEDURE_EDIT else Capability.PROCEDURE_CREATE
        if (!accessPolicy.can(requiredProcCapability, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.${requiredProcCapability.name}"))
        }
        val clinicId = session.activeClinicId

        if (patientId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("Cannot save procedure with blank patientId"))
        }

        Log.d("AO_FORENSIC_B1_SAVE", "ClinicalRepository.saveProcedureWithFinancialConsequence START startTimestamp=${System.currentTimeMillis()}")
        Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_REPOSITORY_START | type=$procedureType")
        val repoStartTime = SystemClock.elapsedRealtime()
        return try {
            var resolvedVisit: VisitEntity? = null
            var resolvedToothRecord: ToothRecordEntity? = null

            Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_NONCANCELLABLE_START")
            withContext(NonCancellable) {
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_ROOM_TX_START")
                val txStartTime = SystemClock.elapsedRealtime()
                try {
                    db.withTransaction {
                        val now = clock.now()

                        val existingRecord = if (!existingRecordId.isNullOrBlank()) {
                            val found = toothDao.getByIdOnce(existingRecordId)
                                ?: throw IllegalStateException("SECURITY_VIOLATION: Existing record $existingRecordId not found")
                            if (found.clinicId != clinicId) {
                                throw IllegalStateException("SECURITY_VIOLATION: Context mismatch on existing record edit (clinicId mismatch)")
                            }
                            val recordVisit = visitDao.getByIdOnce(found.visitId)
                            if (recordVisit == null || recordVisit.patientId != patientId) {
                                throw IllegalStateException("SECURITY_VIOLATION: Context mismatch on existing record edit (patientId mismatch)")
                            }
                            if (found.toothNumber != toothNumber) {
                                throw IllegalStateException("SECURITY_VIOLATION: Context mismatch on existing record edit (toothNumber mismatch)")
                            }
                            if (found.procedureType != procedureType) {
                                throw IllegalStateException("SECURITY_VIOLATION: Context mismatch on existing record edit (procedureType mismatch)")
                            }
                            // The record keeps the visit that started the treatment. Continuing it in a
                            // later visit is allowed; the session records the visit it was worked in.
                            if (recordVisit.clinicId != clinicId) {
                                throw IllegalStateException("SECURITY_VIOLATION: Context mismatch on existing record edit (visitId mismatch)")
                            }
                            // Financial Cost Immutability Check: removed restriction blocking price edits after financial posting (prices remain editable at any time).
                            found
                        } else {
                            null
                        }

                        val existingChargeBeforeSave = if (existingRecord != null) {
                            db.ledgerDao().getById("CHG_${existingRecord.id}")
                        } else {
                            null
                        }

                        // 1. Visit Resolution / Creation
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_TX_VISIT_START")
                        val visitObj = if (!Routes.isSyntheticVisitId(explicitVisitId)) {
                            val existing = visitDao.getByIdOnce(explicitVisitId!!)
                            if (existing == null || existing.patientId != patientId || existing.clinicId != clinicId || existing.isDeleted) {
                                throw IllegalStateException("Invalid or unauthorized visit ID: $explicitVisitId")
                            }
                            existing
                        } else {
                            val res = encounterRepo.resolveOrCreateActiveVisit(patientId, explicitAppointmentId)
                            when (res) {
                                is AppResult.Success -> res.data
                                is AppResult.Error -> throw IllegalStateException(res.error.message)
                            }
                        }

                        if (!visitObj.isClosed && visitObj.status != EncounterStatus.COMPLETED) {
                            val existingInDb = visitDao.getByIdOnce(visitObj.clinicId, visitObj.id)
                            if (existingInDb == null) {
                                val existingOpen = visitDao.getByPatientIdOnce(visitObj.patientId).find {
                                    it.clinicId == visitObj.clinicId && !it.isClosed && it.status != EncounterStatus.COMPLETED && it.status != EncounterStatus.UNKNOWN && !it.isDeleted && it.id != visitObj.id
                                }
                                if (existingOpen != null) {
                                    throw IllegalStateException("MULTIPLE_OPEN_VISITS: Patient ${visitObj.patientId} already has open visit ${existingOpen.id}")
                                }
                            }
                        }
                        visitDao.upsert(visitObj)
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_TX_VISIT_END")

                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_TX_OUTBOX_VISIT_START")
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = visitObj.id,
                                collection = "visits",
                                documentId = visitObj.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_TX_OUTBOX_VISIT_END")
                        resolvedVisit = visitObj

                        // 1.5 Case Resolution & Auto-Continuation / Creation
                        Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_TX_CASE_START")
                    val linkedTeeth = when (details) {
                        is ProcedureDetails.FillingDetails -> details.linkedTeeth
                        is ProcedureDetails.RctDetails -> details.linkedTeeth
                        is ProcedureDetails.ExtractionDetails -> details.linkedTeeth
                        is ProcedureDetails.ProsthodonticDetails -> details.units.map { it.toothNumber }
                        is ProcedureDetails.RpdDetails -> details.teethPresent
                        is ProcedureDetails.ScalingDetails -> details.linkedTeeth
                        is ProcedureDetails.GeneralProcedureDetails -> details.linkedTeeth
                        else -> emptyList()
                    }
                    val allTeeth = (linkedTeeth + toothNumber).filter { it > 0 }.distinct().sorted()
                    val newScope = if (allTeeth.isEmpty()) {
                        TreatmentCaseScope.General
                    } else if (allTeeth.size == 1) {
                        TreatmentCaseScope.SingleTooth(allTeeth.first())
                    } else {
                        TreatmentCaseScope.MultiTooth(allTeeth.toSet())
                    }

                    fun compareScopes(existing: TreatmentCaseScope, new: TreatmentCaseScope): ScopeMatchResult {
                        return when (existing) {
                            is TreatmentCaseScope.SingleTooth -> {
                                when (new) {
                                    is TreatmentCaseScope.SingleTooth -> if (existing.toothNumber == new.toothNumber) ScopeMatchResult.EXACT_MATCH else ScopeMatchResult.DISJOINT
                                    is TreatmentCaseScope.MultiTooth -> if (new.teeth.contains(existing.toothNumber)) ScopeMatchResult.SUBSET else ScopeMatchResult.DISJOINT
                                    else -> ScopeMatchResult.DISJOINT
                                }
                            }
                            is TreatmentCaseScope.MultiTooth -> {
                                when (new) {
                                    is TreatmentCaseScope.SingleTooth -> if (existing.teeth.contains(new.toothNumber)) ScopeMatchResult.SUPERSET else ScopeMatchResult.DISJOINT
                                    is TreatmentCaseScope.MultiTooth -> {
                                        val intersection = existing.teeth.intersect(new.teeth)
                                        when {
                                            existing.teeth == new.teeth -> ScopeMatchResult.EXACT_MATCH
                                            existing.teeth.containsAll(new.teeth) -> ScopeMatchResult.SUBSET
                                            new.teeth.containsAll(existing.teeth) -> ScopeMatchResult.SUPERSET
                                            intersection.isNotEmpty() -> ScopeMatchResult.PARTIAL_OVERLAP
                                            else -> ScopeMatchResult.DISJOINT
                                        }
                                    }
                                    else -> ScopeMatchResult.DISJOINT
                                }
                            }
                            is TreatmentCaseScope.FullMouth -> if (new is TreatmentCaseScope.FullMouth) ScopeMatchResult.EXACT_MATCH else ScopeMatchResult.DISJOINT
                            is TreatmentCaseScope.General -> if (new is TreatmentCaseScope.General) ScopeMatchResult.EXACT_MATCH else ScopeMatchResult.DISJOINT
                        }
                    }

                    val activeCases = db.treatmentCaseDao().getActiveCasesForPatientOnce(clinicId, patientId)
                    val matchingCases = activeCases.mapNotNull { c ->
                        val existingScope = try {
                            TreatmentCaseScope.parse(c.toothNumber, c.targetTeethJson)
                        } catch (e: Exception) {
                            throw IllegalStateException("CORRUPTED_CASE_SCOPE: Active case ${c.id} has malformed scope: ${e.message}", e)
                        }

                        val match = compareScopes(existingScope, newScope)
                        when (match) {
                            ScopeMatchResult.EXACT_MATCH, ScopeMatchResult.SUBSET -> c
                            ScopeMatchResult.SUPERSET, ScopeMatchResult.PARTIAL_OVERLAP -> throw IllegalStateException("AMBIGUOUS_CASE: Partial overlap or superset mismatch with active case ${c.id}. User choice required.")
                            ScopeMatchResult.DISJOINT -> null
                        }
                    }

                    val resolvedCaseId = when {
                        !selectedCaseId.isNullOrBlank() -> {
                            if (!accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session)) {
                                throw IllegalStateException("PERMISSION_DENIED: User lacks Capability.TREATMENT_CASE_EDIT")
                            }
                            val candidate = db.treatmentCaseDao().getByIdOnce(clinicId, selectedCaseId)
                            if (candidate == null || candidate.patientId != patientId || candidate.clinicId != clinicId || candidate.status != TreatmentCaseStatus.IN_PROGRESS || candidate.isDeleted) {
                                throw IllegalStateException("SECURITY_VIOLATION: Selected case $selectedCaseId is invalid, inactive, deleted, or does not belong to patient $patientId in clinic $clinicId")
                            }
                            candidate.id
                        }
                        forceNewCase -> {
                            if (!accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session)) {
                                throw IllegalStateException("PERMISSION_DENIED: User lacks Capability.TREATMENT_CASE_EDIT")
                            }
                            val newCase = TreatmentCaseEntity(
                                id = IdGenerator.case(),
                                clinicId = clinicId,
                                patientId = patientId,
                                toothNumber = allTeeth.firstOrNull(),
                                targetTeethJson = if (allTeeth.size > 1) Json.encodeToString(allTeeth) else null,
                                procedureType = procedureType,
                                recommendationId = null,
                                status = TreatmentCaseStatus.IN_PROGRESS,
                                startedAt = now,
                                updatedAt = now
                            )
                            db.treatmentCaseDao().upsert(newCase)
                            db.pendingPushDao().insert(
                                PendingPushEntity(
                                    id = newCase.id,
                                    collection = "treatment_cases",
                                    documentId = newCase.id,
                                    clinicId = clinicId,
                                    dataJson = "",
                                    createdAt = now,
                                    isDelete = false
                                )
                            )
                            newCase.id
                        }
                        matchingCases.isEmpty() -> {
                            if (!accessPolicy.can(Capability.TREATMENT_CASE_EDIT, session)) {
                                throw IllegalStateException("PERMISSION_DENIED: User lacks Capability.TREATMENT_CASE_EDIT")
                            }
                            val newCase = TreatmentCaseEntity(
                                id = IdGenerator.case(),
                                clinicId = clinicId,
                                patientId = patientId,
                                toothNumber = allTeeth.firstOrNull(),
                                targetTeethJson = if (allTeeth.size > 1) Json.encodeToString(allTeeth) else null,
                                procedureType = procedureType,
                                recommendationId = null,
                                status = TreatmentCaseStatus.IN_PROGRESS,
                                startedAt = now,
                                updatedAt = now
                            )
                            db.treatmentCaseDao().upsert(newCase)
                            db.pendingPushDao().insert(
                                PendingPushEntity(
                                    id = newCase.id,
                                    collection = "treatment_cases",
                                    documentId = newCase.id,
                                    clinicId = clinicId,
                                    dataJson = "",
                                    createdAt = now,
                                    isDelete = false
                                )
                            )
                            newCase.id
                        }
                        matchingCases.size == 1 -> {
                            matchingCases.first().id
                        }
                        else -> {
                            throw IllegalStateException("AMBIGUOUS_CASE: Multiple active cases match procedure scope. User choice required.")
                        }
                    }

                    // 2. ToothRecord Mutation
                    val recordId = existingRecordId ?: IdGenerator.record()

                    // Guard: if no existing record is being edited, but a charge with this record ID already exists, it's a data inconsistency (charge exists without procedure row).
                    if (existingRecord == null) {
                        val conflictingCharge = db.ledgerDao().getById("CHG_$recordId")
                        if (conflictingCharge != null) {
                            throw IllegalStateException("FINANCIAL_IMMUTABILITY_VIOLATION: Procedure charge already exists for non-existent procedure record $recordId")
                        }
                    }
                    
                    val procedureNotes = when (details) {
                        is ProcedureDetails.FillingDetails -> details.notes
                        is ProcedureDetails.RctDetails -> details.notes
                        is ProcedureDetails.ExtractionDetails -> details.notes
                        is ProcedureDetails.ImpactedSurgeryDetails -> details.notes
                        is ProcedureDetails.AbscessDrainageDetails -> details.notes
                        is ProcedureDetails.BoneGraftDetails -> details.notes
                        is ProcedureDetails.SinusLiftDetails -> details.notes
                        is ProcedureDetails.ImplantPlacementDetails -> details.notes
                        is ProcedureDetails.ImplantRestorationDetails -> details.notes
                        is ProcedureDetails.JawFractureFixDetails -> details.notes
                        is ProcedureDetails.ProsthodonticDetails -> details.notes
                        is ProcedureDetails.RestorativeIndirectDetails -> details.notes
                        is ProcedureDetails.RpdDetails -> details.notes
                        is ProcedureDetails.ScalingDetails -> details.notes
                        is ProcedureDetails.DeepScalingDetails -> details.notes
                        is ProcedureDetails.PeriodontalDetails -> details.notes
                        is ProcedureDetails.GingivectomyDetails -> details.notes
                        is ProcedureDetails.GumGraftDetails -> details.notes
                        is ProcedureDetails.GeneralProcedureDetails -> details.notes
                        is ProcedureDetails.PulpotomyDetails -> details.notes
                        is ProcedureDetails.PulpectomyDetails -> details.notes
                        is ProcedureDetails.VitalPulpDetails -> details.notes
                        is ProcedureDetails.PedoDetails -> details.notes
                        is ProcedureDetails.BiopsyDetails -> details.notes
                        is ProcedureDetails.PrescriptionDetails -> details.notes
                        is ProcedureDetails.ReferralDetails -> details.reason
                        is ProcedureDetails.TmdDetails -> details.symptoms
                        is ProcedureDetails.ApplianceDetails -> details.notes
                        is ProcedureDetails.FluorideDetails -> details.notes
                        is ProcedureDetails.SealantDetails -> details.notes
                        is ProcedureDetails.PedoVisitDetails -> details.notes
                    }

                    // Encounter-Scoped Session Create/Update Semantics
                    val snapshotJson = ProcedureSerializer.serializeClinicalSnapshot(details)
                    val storedDetails = existingRecord?.detailsJson?.takeIf { it.isNotBlank() && it != "{}" }?.let {
                        try { ProcedureDetails.parse(it, procedureType) } catch (_: Exception) { null }
                    }
                    val existingSessions = (storedDetails?.sessions?.takeIf { it.isNotEmpty() } ?: details.sessions).toMutableList()
                    val existingSession = existingSessions.firstOrNull { it.visitId == visitObj.id }
                    val currentDocName = session.actorName
                    val effectiveDoctorId = doctorId.ifBlank { session.uid }
                    val incomingNotes = procedureNotes.ifBlank { "Clinical work performed" }

                    if (visitObj.isClosed) {
                        if (existingSession == null && procedureType != ProcedureType.DRUG_PRESCRIPTION) {
                            throw IllegalStateException("CLOSED_ENCOUNTER_IMMUTABILITY_VIOLATION: Historical treatment progress for a closed encounter cannot be modified.")
                        }
                    }

                    val matchedSessionIndex = existingSessions.indexOfFirst { it.visitId == visitObj.id }
                    val deterministicSessionId = existingSession?.id?.takeIf { it.isNotBlank() } ?: IdGenerator.session(recordId, visitObj.id)

                    if (matchedSessionIndex >= 0) {
                        val existing = existingSessions[matchedSessionIndex]
                        val incoming = details.sessions.firstOrNull { it.visitId == visitObj.id }
                        existingSessions[matchedSessionIndex] = (incoming ?: existing).copy(
                            id = deterministicSessionId,
                            date = existing.date,
                            doctorId = if (visitObj.isClosed) existing.doctorId else effectiveDoctorId.ifBlank { existing.doctorId },
                            doctorName = if (visitObj.isClosed) existing.doctorName else currentDocName.ifBlank { existing.doctorName },
                            notes = incomingNotes,
                            clinicalSnapshotJson = snapshotJson
                        )
                    } else {
                        val newSess = TreatmentSession(
                            id = deterministicSessionId,
                            visitId = visitObj.id,
                            date = now,
                            doctorId = effectiveDoctorId,
                            doctorName = currentDocName,
                            notes = incomingNotes,
                            clinicalSnapshotJson = snapshotJson
                        )
                        existingSessions.add(newSess)
                    }
                    val finalDetailsJson = ProcedureDetailsGuard.resolveFinalDetailsJson(
                        storedDetailsJson = existingRecord?.detailsJson,
                        incomingDetails = details,
                        existingSessions = existingSessions,
                        procedureType = procedureType
                    )

                    val toothRecord = ToothRecordEntity(
                        id = recordId,
                        visitId = existingRecord?.visitId ?: visitObj.id,
                        caseId = existingRecord?.caseId ?: resolvedCaseId,
                        clinicId = clinicId,
                        toothNumber = toothNumber,
                        procedureType = procedureType,
                        status = status,
                        detailsJson = finalDetailsJson,
                        cost = cost,
                        costPiastres = Piastres.fromPounds(cost),
                        discount = discount,
                        discountPiastres = Piastres.fromPounds(discount),
                        refund = 0.0,
                        refundPiastres = 0L,
                        symptomsJson = existingRecord?.symptomsJson ?: "{}",
                        snapshotPrice = cost,
                        snapshotPricePiastres = Piastres.fromPounds(cost),
                        snapshotVariant = snapshotVariant,
                        isClosed = false,
                        syncStatus = "SYNCED",
                        lastModifiedBy = syncManager.deviceId,
                        updatedAt = now,
                        creationTimestamp = if ((existingRecord?.creationTimestamp ?: 0L) > 0L) existingRecord!!.creationTimestamp else now,
                        groupId = if (isEdit) existingRecord?.groupId else groupId,
                        objectiveId = existingRecord?.objectiveId,
                        doctorId = doctorId,
                        doctorName = if (existingRecord?.doctorName.orEmpty().isNotBlank()) existingRecord!!.doctorName else session.actorName,
                        doctorShareAmount = 0.0,
                        logicalClock = logicalClockProvider.nextClock(),
                        sourceDeviceId = syncManager.deviceId,
                        version = (existingRecord?.version ?: 0) + 1
                    )

                    // Parent ToothRecordEntity must be persisted in tooth_records BEFORE child treatment_sessions
                    toothDao.upsert(toothRecord)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = toothRecord.id,
                            collection = "tooth_records",
                            documentId = toothRecord.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                    resolvedToothRecord = toothRecord

                    if (status == RecordStatus.COMPLETED) {
                        closeLinkedLabOrdersForProcedure(clinicId, recordId, now, session.uid)
                        val factId = "FACT_$recordId"
                        val existingFact = db.clinicalFactDao().getFactByIdOnce(clinicId, factId)
                        if (existingFact == null) {
                            val factEntity = ClinicalFactEntity(
                                id = factId,
                                clinicId = clinicId,
                                patientId = patientId,
                                factType = "PROCEDURE_COMPLETED",
                                sourceRecordId = recordId,
                                subjectJson = Json.encodeToString(mapOf("toothNumber" to toothNumber.toString(), "procedureType" to procedureType.name)),
                                payloadJson = Json.encodeToString(mapOf("status" to status.name, "procedureType" to procedureType.name, "detailsJson" to finalDetailsJson, "cost" to cost.toString())),
                                timestamp = now,
                                actorId = session.uid,
                                version = 1L
                            )
                            db.clinicalFactDao().insertFact(factEntity)
                            db.pendingPushDao().insert(
                                PendingPushEntity(
                                    id = factEntity.id,
                                    collection = "clinical_facts",
                                    documentId = factEntity.id,
                                    clinicId = clinicId,
                                    dataJson = "",
                                    createdAt = now,
                                    isDelete = false
                                )
                            )
                        }
                    }

                    // Canonical Crown Persistence Slice Integration (Additive & Atomic in same TX)
                    if (procedureType == ProcedureType.CROWN) {
                        val crownPayload = when (details) {
                            is ProcedureDetails.ProsthodonticDetails -> CrownPayload(
                                material = details.material.name,
                                units = details.units.ifEmpty { listOf(ProsthoUnit(toothNumber = toothNumber)) }.map { CrownUnit(tooth = it.toothNumber, preparationState = if (it.isPrepared) "Prepared" else "") }
                            )
                            is ProcedureDetails.RestorativeIndirectDetails -> CrownPayload(
                                material = details.material.name,
                                units = listOf(CrownUnit(tooth = toothNumber, preparationState = "Prepared"))
                            )
                            else -> CrownPayload(
                                material = "ZIRCONIA",
                                units = listOf(CrownUnit(tooth = toothNumber, preparationState = "Prepared"))
                            )
                        }
                        val crownPayloadJson = kotlinx.serialization.json.Json.encodeToString(crownPayload)
                        val crownEntity = CanonicalCrownProcedureEntity(
                            id = recordId,
                            clinicId = clinicId,
                            patientId = patientId,
                            visitId = visitObj.id,
                            caseId = existingRecord?.caseId ?: resolvedCaseId,
                            contextJson = "{}",
                            lifecycle = if (status == RecordStatus.COMPLETED) CanonicalClinicalLifecycle.DONE else CanonicalClinicalLifecycle.ACTIVE,
                            crownPayloadJson = crownPayloadJson,
                            version = existingRecord?.version ?: 1L,
                            logicalClock = toothRecord.logicalClock,
                            sourceDeviceId = syncManager.deviceId,
                            migrationLineageId = existingRecordId,
                            createdAt = toothRecord.creationTimestamp,
                            updatedAt = now
                        )
                        db.canonicalCrownProcedureDao().upsertCrown(crownEntity)
                    }

                    // Canonical General TreatmentProcedure Persistence Slice Integration (Additive & Atomic in same TX)
                    val canonicalProcedureType = try {
                        CanonicalProcedureType.valueOf(procedureType.name)
                    } catch (_: Exception) {
                        CanonicalProcedureType.UNSPECIFIED_GENERAL
                    }
                    val canonicalSpecialty = resolveSpecialty(procedureType)
                    val canonicalLifecycle = if (status == RecordStatus.COMPLETED) CanonicalClinicalLifecycle.DONE else CanonicalClinicalLifecycle.ACTIVE
                    val sitesList = when (details) {
                        is ProcedureDetails.ProsthodonticDetails -> details.units.ifEmpty { listOf(ProsthoUnit(toothNumber = toothNumber)) }.map { ProcedureSite.Tooth(it.toothNumber) }
                        is ProcedureDetails.RestorativeIndirectDetails -> listOf(ProcedureSite.Tooth(toothNumber))
                        is ProcedureDetails.FillingDetails -> details.linkedTeeth.ifEmpty { listOf(toothNumber) }.map { ProcedureSite.Tooth(it) }
                        else -> listOf(ProcedureSite.Tooth(toothNumber))
                    }
                    val sitesJson = Json.encodeToString<List<ProcedureSite>>(sitesList)

                    val canonicalProcedureEntity = CanonicalClinicalProcedureEntity(
                        id = recordId,
                        clinicId = clinicId,
                        patientId = patientId,
                        procedureType = canonicalProcedureType,
                        specialty = canonicalSpecialty,
                        lifecycle = canonicalLifecycle,
                        sitesJson = sitesJson,
                        createdAt = existingRecord?.creationTimestamp ?: now,
                        updatedAt = now,
                        legacyVisitId = visitObj.id
                    )
                    db.canonicalProcedureDao().upsertProcedure(canonicalProcedureEntity)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = recordId,
                            collection = "canonical_clinical_procedures",
                            documentId = recordId,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    // Persist session entities to treatment_sessions table AFTER parent ToothRecordEntity exists
                    val sessionToUseId = existingSessions.firstOrNull()?.id?.ifBlank { IdGenerator.transaction() } ?: IdGenerator.transaction()
                    if (existingSessions.isNotEmpty()) {
                        existingSessions.forEachIndexed { index, sess ->
                            val sessionId = if (index == 0) sessionToUseId else sess.id.ifBlank { IdGenerator.transaction() }
                            val sessionEntity = TreatmentSessionEntity(
                                id = sessionId,
                                procedureId = recordId,
                                visitId = sess.visitId.ifBlank { visitObj.id },
                                timestamp = sess.date,
                                notes = sess.notes,
                                clinicalSnapshotJson = sess.clinicalSnapshotJson
                            )
                            db.treatmentSessionDao().upsert(sessionEntity)
                            db.pendingPushDao().insert(
                                PendingPushEntity(
                                    id = sessionEntity.id,
                                    collection = "treatment_sessions",
                                    documentId = sessionEntity.id,
                                    clinicId = clinicId,
                                    dataJson = "",
                                    createdAt = now,
                                    isDelete = false
                                )
                            )
                        }
                    } else {
                        val defaultSessionEntity = TreatmentSessionEntity(
                            id = sessionToUseId,
                            procedureId = recordId,
                            visitId = visitObj.id,
                            timestamp = now,
                            notes = "Default session for procedure",
                            clinicalSnapshotJson = null
                        )
                        db.treatmentSessionDao().upsert(defaultSessionEntity)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = defaultSessionEntity.id,
                                collection = "treatment_sessions",
                                documentId = defaultSessionEntity.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    // Persist canals if present in details (clear old canals for session first and push deletes for removed ones)
                    val existingCanals = db.canalDao().getForSession(sessionToUseId)
                    val extractedCanals = when (details) {
                        is ProcedureDetails.RctDetails -> details.canals
                        else -> emptyList()
                    }
                    val newCanalIds = extractedCanals.map { "${sessionToUseId}_${it.name.lowercase().replace(" ", "_")}" }.toSet()

                    existingCanals.filter { it.id !in newCanalIds }.forEach { oldCanal ->
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = "DEL_${oldCanal.id}",
                                collection = "canals",
                                documentId = oldCanal.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = true
                            )
                        )
                    }

                    db.canalDao().deleteForSession(sessionToUseId)

                    extractedCanals.forEach { canal ->
                        val canalId = "${sessionToUseId}_${canal.name.lowercase().replace(" ", "_")}"
                        val canalEntity = CanalEntity(
                            id = canalId,
                            sessionId = sessionToUseId,
                            name = canal.name,
                            workingLengthMm = canal.workingLengthMm,
                            obturated = canal.obturated,
                            timestamp = now
                        )
                        db.canalDao().upsert(canalEntity)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = canalId,
                                collection = "canals",
                                documentId = canalId,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }

                    // 3. Financial Charge Creation via LedgerEngine
                    if (status == RecordStatus.ACTIVE || status == RecordStatus.COMPLETED) {
                        if (procedureType != ProcedureType.DRUG_PRESCRIPTION && (cost > 0.01 || discount > 0.01)) {
                            ledgerEngine.chargeForProcedure(
                                recordId = toothRecord.id,
                                patientId = patientId,
                                visitId = visitObj.id,
                                cost = cost,
                                discount = discount,
                                doctorId = doctorId,
                                labFee = labFee,
                                labOrderId = labOrderId,
                                date = visitObj.visitDate.takeIf { it > 0 } ?: now
                            )
                        } else if (procedureType != ProcedureType.DRUG_PRESCRIPTION && existingChargeBeforeSave != null) {
                            ledgerEngine.chargeForProcedure(
                                recordId = toothRecord.id,
                                patientId = patientId,
                                visitId = visitObj.id,
                                cost = 0.0,
                                discount = 0.0,
                                doctorId = doctorId,
                                labFee = 0.0,
                                labOrderId = null,
                                date = visitObj.visitDate.takeIf { it > 0 } ?: now
                            )
                        }
                    }

                    // 4. Audit Log Insertion
                    val costChanged = existingRecord != null && existingChargeBeforeSave != null && Math.abs(cost - existingRecord.cost) > 0.01

                    if (costChanged && visitObj.isClosed) {
                        val priceAudit = AuditLogEntity(
                            id = "AUD_${now}_PRICE_${toothRecord.id}",
                            clinicId = clinicId,
                            doctorId = session.uid.ifBlank { syncManager.getCurrentUserUid() },
                            doctorName = "System Doctor",
                            patientId = patientId,
                            action = AuditActions.EDIT_PROCEDURE_PRICE,
                            entityType = "ToothRecord",
                            entityId = toothRecord.id,
                            oldValue = existingRecord.cost.toString(),
                            newValue = cost.toString(),
                            timestamp = now
                        )
                        val closeAudit = AuditLogEntity(
                            id = "AUD_${now}_${toothRecord.id}",
                            clinicId = clinicId,
                            doctorId = session.uid.ifBlank { syncManager.getCurrentUserUid() },
                            doctorName = "System Doctor",
                            patientId = patientId,
                            action = AuditActions.EDIT_PROCEDURE_AFTER_CLOSE,
                            entityType = "ToothRecord",
                            entityId = toothRecord.id,
                            oldValue = visitObj.id,
                            newValue = status.name,
                            timestamp = now
                        )
                        db.auditLogDao().insert(priceAudit)
                        db.auditLogDao().insert(closeAudit)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = priceAudit.id,
                                collection = "audit_logs",
                                documentId = priceAudit.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = closeAudit.id,
                                collection = "audit_logs",
                                documentId = closeAudit.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    } else if (costChanged) {
                        val priceAudit = AuditLogEntity(
                            id = "AUD_${now}_${toothRecord.id}",
                            clinicId = clinicId,
                            doctorId = session.uid.ifBlank { syncManager.getCurrentUserUid() },
                            doctorName = "System Doctor",
                            patientId = patientId,
                            action = AuditActions.EDIT_PROCEDURE_PRICE,
                            entityType = "ToothRecord",
                            entityId = toothRecord.id,
                            oldValue = existingRecord.cost.toString(),
                            newValue = cost.toString(),
                            timestamp = now
                        )
                        db.auditLogDao().insert(priceAudit)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = priceAudit.id,
                                collection = "audit_logs",
                                documentId = priceAudit.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    } else if (visitObj.isClosed) {
                        val closeAudit = AuditLogEntity(
                            id = "AUD_${now}_${toothRecord.id}",
                            clinicId = clinicId,
                            doctorId = session.uid.ifBlank { syncManager.getCurrentUserUid() },
                            doctorName = "System Doctor",
                            patientId = patientId,
                            action = AuditActions.EDIT_PROCEDURE_AFTER_CLOSE,
                            entityType = "ToothRecord",
                            entityId = toothRecord.id,
                            oldValue = visitObj.id,
                            newValue = status.name,
                            timestamp = now
                        )
                        db.auditLogDao().insert(closeAudit)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = closeAudit.id,
                                collection = "audit_logs",
                                documentId = closeAudit.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    } else {
                        val standardAudit = AuditLogEntity(
                            id = "AUD_${now}_${toothRecord.id}",
                            clinicId = clinicId,
                            doctorId = session.uid.ifBlank { syncManager.getCurrentUserUid() },
                            doctorName = "System Doctor",
                            patientId = patientId,
                            action = if (status == RecordStatus.COMPLETED) AuditActions.COMPLETE_PROCEDURE else AuditActions.SAVE_PROCEDURE,
                            entityType = "ToothRecord",
                            entityId = toothRecord.id,
                            oldValue = null,
                            newValue = status.name,
                            timestamp = now
                        )
                        db.auditLogDao().insert(standardAudit)
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = standardAudit.id,
                                collection = "audit_logs",
                                documentId = standardAudit.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                    }
                }
                    val txDuration = SystemClock.elapsedRealtime() - txStartTime
                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_ROOM_TX_COMMIT | durationMs=$txDuration")
                } catch (txe: Exception) {
                    val txDuration = SystemClock.elapsedRealtime() - txStartTime
                    Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_ROOM_TX_ERROR | class=${txe.javaClass.simpleName}, message=${txe.message}, durationMs=$txDuration")
                    throw txe
                }
                Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_NONCANCELLABLE_END")
            }
            val repoDuration = SystemClock.elapsedRealtime() - repoStartTime
            Log.d("AO_FORENSIC_SAVE", "[elapsed=${SystemClock.elapsedRealtime()}, thread=${Thread.currentThread().name}] SAVE_REPOSITORY_RETURN | SUCCESS | durationMs=$repoDuration")

            Log.d("AO_FORENSIC_B1_SAVE", "ClinicalRepository.saveProcedureWithFinancialConsequence COMMITTED commitTimestamp=${System.currentTimeMillis()}")

            AppResult.Success(Pair(resolvedVisit!!, resolvedToothRecord!!))
        } catch (e: Exception) {
            Log.e("AO_FORENSIC_B1_SAVE", "ClinicalRepository.saveProcedureWithFinancialConsequence EXCEPTION: ${e.message}", e)
            val msg = e.message ?: ""
            if (msg.startsWith("PERMISSION_DENIED")) {
                AppResult.Error(AppError.AuthError(msg))
            } else if (msg.startsWith("AMBIGUOUS_CASE") || msg.startsWith("CORRUPTED_CASE_SCOPE")) {
                val activeCases = db.treatmentCaseDao().getActiveCasesForPatientOnce(clinicId, patientId)
                AppResult.Error(AppError.ConflictError(msg, activeCases))
            } else {
                AppResult.Error(AppError.DatabaseError("Failed to save procedure atomically: ${e.message}", e))
            }
        }
    }

    suspend fun upsertToothRecord(r: ToothRecordEntity): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        if (r.clinicId != session.activeClinicId) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: ToothRecord clinicId mismatch. Expected: ${session.activeClinicId}, Got: ${r.clinicId}"))
        }
        if (Routes.isSyntheticVisitId(r.visitId)) {
            return AppResult.Error(AppError.DatabaseError("Invalid visit context: visitId cannot be 'current' or blank during persistence"))
        }
        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    
                    val sequenced = if (r.replaySequence == 0L) {
                        r.copy(
                            replaySequence = 0L, 
                            logicalClock = logicalClockProvider.nextClock(),
                            sourceDeviceId = syncManager.deviceId
                        )
                    } else {
                        r
                    }

                    val updated = sequenced.copy(
                        lastModifiedBy = syncManager.deviceId,
                        creationTimestamp = if (sequenced.creationTimestamp == 0L) now else sequenced.creationTimestamp,
                        updatedAt = now,
                        version = sequenced.version + 1
                    )
                    val rowId = toothDao.upsert(updated)
                    if (rowId != -1L) {
                        val visitObj = visitDao.getByIdOnce(r.visitId)
                        val clinicId = visitObj?.clinicId ?: sessionManager.session.value.activeClinicId
                        if (updated.status == RecordStatus.COMPLETED) {
                            closeLinkedLabOrdersForProcedure(clinicId, updated.id, now, session.uid)
                        }
                        db.pendingPushDao().insert(
                            PendingPushEntity(
                                id = updated.id,
                                collection = "tooth_records",
                                documentId = updated.id,
                                clinicId = clinicId,
                                dataJson = "",
                                createdAt = now,
                                isDelete = false
                            )
                        )
                        
                        if (visitObj != null) {
                            if (updated.status != RecordStatus.PROPOSED && updated.status != RecordStatus.EXISTING) {
                                ledgerEngine.chargeForProcedure(
                                    recordId = updated.id,
                                    patientId = visitObj.patientId,
                                    visitId = updated.visitId,
                                    cost = updated.cost,
                                    discount = updated.discount,
                                    doctorId = updated.doctorId,
                                    labFee = 0.0,
                                    date = if (updated.creationTimestamp > 0) updated.creationTimestamp
                                           else System.currentTimeMillis()
                                )
                            }
                        }
                    }
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Upsert tooth record failed", e))
        }
    }

    suspend fun upsertToothRecordLocallyOnly(record: ToothRecordEntity): AppResult<Unit> = try {
        toothDao.upsert(record)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local upsert tooth record failed", e))
    }

    suspend fun deleteToothRecord(id: String): AppResult<Unit> {
        return try {
            val record = toothDao.getByIdOnce(id) ?: return AppResult.Success(Unit)
            if (record.isDeleted) return AppResult.Success(Unit)
            val now = clock.now()
            val userId = syncManager.getCurrentUserUid()

            withContext(NonCancellable) {
                db.withTransaction {
                    val updated = record.copy(
                        isDeleted = true,
                        deletedAt = now,
                        deletedBy = userId,
                        updatedAt = now,
                        version = record.version + 1
                    )
                    toothDao.upsert(updated)
                    val visitObj = visitDao.getByIdOnce(record.visitId)
                    val clinicId = visitObj?.clinicId ?: sessionManager.session.value.activeClinicId
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = record.id,
                            collection = "tooth_records",
                            documentId = record.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = true
                        )
                    )
                    ledgerEngine.reverseEntry("CHG_$id")
                    ledgerEngine.reverseEntry("DSC_$id")

                    // TreatmentCase lifecycle reconciliation
                    val caseId = record.caseId
                    if (!caseId.isNullOrBlank()) {
                        val remainingRecords = toothDao.getByCaseIdOnce(caseId).filter { !it.isDeleted && it.id != id }
                        if (remainingRecords.isEmpty()) {
                            val parentCase = db.treatmentCaseDao().getByIdOnce(clinicId, caseId)
                            if (parentCase != null && parentCase.status == TreatmentCaseStatus.IN_PROGRESS && !parentCase.isDeleted) {
                                val abandonedCase = parentCase.copy(
                                    status = TreatmentCaseStatus.ABANDONED,
                                    completedAt = now,
                                    updatedAt = now,
                                    version = parentCase.version + 1
                                )
                                db.treatmentCaseDao().upsert(abandonedCase)
                                db.pendingPushDao().insert(
                                    PendingPushEntity(
                                        id = abandonedCase.id,
                                        collection = "treatment_cases",
                                        documentId = abandonedCase.id,
                                        clinicId = clinicId,
                                        dataJson = "",
                                        createdAt = now,
                                        isDelete = false
                                    )
                                )
                            }
                        }
                    }
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Soft delete tooth record failed", e))
        }
    }

    suspend fun saveClinicalFinding(
        patientId: String,
        toothNumber: Int,
        findingType: FindingType,
        description: String,
        details: ProcedureDetails,
        explicitVisitId: String? = null,
        existingRecordId: String? = null
    ): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        val isEdit = !existingRecordId.isNullOrBlank()
        val requiredCapability = if (isEdit) Capability.PROCEDURE_EDIT else Capability.PROCEDURE_CREATE
        if (!accessPolicy.can(requiredCapability, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.${requiredCapability.name}"))
        }
        val clinicId = session.activeClinicId
        if (patientId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("Cannot save finding with blank patientId"))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val recordId = existingRecordId ?: IdGenerator.record()
                    val encodedDetailsJson = ProcedureDetails.encode(details)

                    val findingId = if (existingRecordId?.startsWith("CF_") == true) existingRecordId else "CF_$recordId"
                    val sitesList = when (details) {
                        is ProcedureDetails.FillingDetails -> details.linkedTeeth.ifEmpty { listOf(toothNumber) }.map { ProcedureSite.Tooth(it) }
                        else -> listOf(ProcedureSite.Tooth(toothNumber))
                    }
                    val siteJson = Json.encodeToString<List<ProcedureSite>>(sitesList)

                    val findingEntity = CanonicalClinicalFindingEntity(
                        id = findingId,
                        clinicId = clinicId,
                        patientId = patientId,
                        siteJson = siteJson,
                        findingType = findingType,
                        description = description.ifBlank { "Caries finding for tooth $toothNumber" },
                        timestamp = now,
                        detailsJson = encodedDetailsJson
                    )
                    db.canonicalProcedureDao().upsertFinding(findingEntity)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = findingEntity.id,
                            collection = "canonical_clinical_findings",
                            documentId = findingEntity.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val factId = IdGenerator.generate("FACT_")
                    val factEntity = ClinicalFactEntity(
                        id = factId,
                        clinicId = clinicId,
                        patientId = patientId,
                        factType = "CLINICAL_FINDING",
                        sourceRecordId = findingId,
                        subjectJson = siteJson,
                        payloadJson = Json.encodeToString(
                            mapOf(
                                "findingType" to findingType.name,
                                "description" to description.ifBlank { "Caries finding for tooth $toothNumber" },
                                "detailsJson" to encodedDetailsJson
                            )
                        ),
                        timestamp = now,
                        actorId = session.uid,
                        version = 1L
                    )
                    db.clinicalFactDao().insertFact(factEntity)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = factEntity.id,
                            collection = "clinical_facts",
                            documentId = factEntity.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val auditLogId = IdGenerator.audit()
                    val auditLog = AuditLogEntity(
                        id = auditLogId,
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = patientId,
                        action = AuditActions.CHARTED_FINDING,
                        entityType = "Finding",
                        entityId = findingId,
                        newValue = findingType.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Save clinical finding failed", e))
        }
    }

    suspend fun saveClinicalCondition(
        patientId: String,
        toothNumber: Int,
        procedureType: ProcedureType,
        toothStateStatus: ToothStateStatus,
        details: ProcedureDetails,
        explicitVisitId: String? = null,
        existingRecordId: String? = null
    ): AppResult<Unit> {
        val session = sessionManager.session.value
        if (!session.isAuthorized || session.activeClinicId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("SECURITY_VIOLATION: No active authorized ClinicSession found."))
        }
        val isEdit = !existingRecordId.isNullOrBlank()
        val requiredCapability = if (isEdit) Capability.PROCEDURE_EDIT else Capability.PROCEDURE_CREATE
        if (!accessPolicy.can(requiredCapability, session)) {
            return AppResult.Error(AppError.AuthError("PERMISSION_DENIED: User lacks Capability.${requiredCapability.name}"))
        }
        val clinicId = session.activeClinicId
        if (patientId.isBlank()) {
            return AppResult.Error(AppError.DatabaseError("Cannot save condition with blank patientId"))
        }

        return try {
            withContext(NonCancellable) {
                db.withTransaction {
                    val now = clock.now()
                    val recordId = existingRecordId ?: IdGenerator.record()
                    val encodedDetailsJson = ProcedureDetails.encode(details)

                    val toothStateId = if (existingRecordId?.startsWith("CS_") == true) existingRecordId else "CS_$recordId"
                    val toothStateEntity = CanonicalToothStateEntity(
                        id = toothStateId,
                        clinicId = clinicId,
                        patientId = patientId,
                        toothNumber = toothNumber,
                        status = toothStateStatus,
                        updatedAt = now,
                        detailsJson = encodedDetailsJson
                    )
                    db.canonicalProcedureDao().upsertToothState(toothStateEntity)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = toothStateEntity.id,
                            collection = "canonical_tooth_states",
                            documentId = toothStateEntity.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val factId = IdGenerator.generate("FACT_")
                    val factEntity = ClinicalFactEntity(
                        id = factId,
                        clinicId = clinicId,
                        patientId = patientId,
                        factType = "TOOTH_CONDITION",
                        sourceRecordId = toothStateId,
                        subjectJson = Json.encodeToString(mapOf("toothNumber" to toothNumber.toString())),
                        payloadJson = Json.encodeToString(
                            mapOf(
                                "status" to toothStateStatus.name,
                                "procedureType" to procedureType.name,
                                "detailsJson" to encodedDetailsJson
                            )
                        ),
                        timestamp = now,
                        actorId = session.uid,
                        version = 1L
                    )
                    db.clinicalFactDao().insertFact(factEntity)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = factEntity.id,
                            collection = "clinical_facts",
                            documentId = factEntity.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )

                    val auditLogId = IdGenerator.audit()
                    val auditLog = AuditLogEntity(
                        id = auditLogId,
                        clinicId = clinicId,
                        doctorId = session.uid,
                        doctorName = session.actorName,
                        patientId = patientId,
                        action = AuditActions.CHARTED_CONDITION,
                        entityType = "Condition",
                        entityId = toothStateId,
                        newValue = toothStateStatus.name,
                        timestamp = now
                    )
                    db.auditLogDao().insert(auditLog)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = auditLog.id,
                            collection = "audit_logs",
                            documentId = auditLog.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
            AppResult.Success(Unit)
        } catch (e: Exception) {
            AppResult.Error(AppError.DatabaseError("Save clinical condition failed", e))
        }
    }

    suspend fun deleteToothRecordLocallyOnly(id: String): AppResult<Unit> = try {
        toothDao.deleteById(id)
        AppResult.Success(Unit)
    } catch (e: Exception) {
        AppResult.Error(AppError.DatabaseError("Local delete tooth record failed", e))
    }

    fun getFactsForPatientFlow(patientId: String): Flow<List<ClinicalFactEntity>> {
        val clinicId = sessionManager.session.value.activeClinicId
        if (clinicId.isBlank() || patientId.isBlank()) return flowOf(emptyList())
        return db.clinicalFactDao().getFactsForPatientFlow(clinicId, patientId)
    }

    fun getFindingsForPatientFlow(patientId: String): Flow<List<CanonicalClinicalFindingEntity>> {
        val clinicId = sessionManager.session.value.activeClinicId
        if (clinicId.isBlank() || patientId.isBlank()) return flowOf(emptyList())
        return db.canonicalProcedureDao().getFindingsForPatientFlow(clinicId, patientId)
    }

    fun getToothStatesForPatientFlow(patientId: String): Flow<List<CanonicalToothStateEntity>> {
        val clinicId = sessionManager.session.value.activeClinicId
        if (clinicId.isBlank() || patientId.isBlank()) return flowOf(emptyList())
        return db.canonicalProcedureDao().getToothStatesForPatientFlow(clinicId, patientId)
    }

    suspend fun getFactsForPatientOnce(patientId: String): List<ClinicalFactEntity> {
        val clinicId = sessionManager.session.value.activeClinicId
        if (clinicId.isBlank() || patientId.isBlank()) return emptyList()
        return db.clinicalFactDao().getFactsForPatientOnce(clinicId, patientId)
    }

    private fun resolveSpecialty(type: ProcedureType): SpecialtyType {
        return when (type) {
            ProcedureType.RCT, ProcedureType.ENDO_REtreatment, ProcedureType.APEXIFICATION,
            ProcedureType.REVASCULARIZATION, ProcedureType.PULPOTOMY, ProcedureType.PULPECTOMY,
            ProcedureType.VITAL_PULP_THERAPY -> SpecialtyType.ENDODONTICS

            ProcedureType.FILLING, ProcedureType.INLAY, ProcedureType.ONLAY,
            ProcedureType.OVERLAY, ProcedureType.ENDOCROWN, ProcedureType.CARIES,
            ProcedureType.EXISTING_RESTO -> SpecialtyType.RESTORATIVE

            ProcedureType.CROWN, ProcedureType.BRIDGE, ProcedureType.COMPLETE_DENTURE,
            ProcedureType.VENEER, ProcedureType.RPD, ProcedureType.EXISTING_PROSTHO,
            ProcedureType.BITE_RAISING, ProcedureType.RECEMENTATION, ProcedureType.SPLINTING,
            ProcedureType.NIGHT_GUARD -> SpecialtyType.PROSTHODONTICS

            ProcedureType.SCALING, ProcedureType.DEEP_SCALING, ProcedureType.PERIODONTAL_CHART,
            ProcedureType.GUM_GRAFT, ProcedureType.GINGIVECTOMY -> SpecialtyType.PERIODONTICS

            ProcedureType.EXTRACTION, ProcedureType.IMPACTED_SURGERY, ProcedureType.ABSESS_DRAINAGE,
            ProcedureType.JAW_FRACTURE_FIX, ProcedureType.BONE_GRAFT, ProcedureType.IMPLANT_PLACEMENT,
            ProcedureType.IMPLANT_RESTORATION, ProcedureType.SINUS_LIFT -> SpecialtyType.ORAL_SURGERY

            ProcedureType.FLUORIDE, ProcedureType.SEALANT, ProcedureType.SPACE_MAINTAINER,
            ProcedureType.PEDO_GEN -> SpecialtyType.PEDIATRIC

            ProcedureType.BIOPSY, ProcedureType.ORAL_LESION_DX, ProcedureType.TMJ_THERAPY,
            ProcedureType.OCCLUSAL_SPLINT, ProcedureType.DRUG_PRESCRIPTION,
            ProcedureType.HOSPITAL_REFERRAL, ProcedureType.BLEACHING,
            ProcedureType.FOLLOW_UP -> SpecialtyType.REFERRAL

            else -> SpecialtyType.GENERAL
        }
    }

    private suspend fun closeLinkedLabOrdersForProcedure(clinicId: String, procedureId: String, now: Long, actorUid: String) {
        val linkedOrders = db.labOrderDao().labOrdersForProcedureOnce(clinicId, procedureId)
        for (order in linkedOrders) {
            if (validateAutoCloseTransition(order.status, "DELIVERED") is AppResult.Success) {
                val updatedOrder = order.copy(
                    status = "DELIVERED",
                    receivedDate = order.receivedDate,
                    deliveredDate = now,
                    deliveredToPatientAt = now,
                    updatedAt = now,
                    version = order.version + 1,
                    lastModifiedBy = actorUid
                )
                db.labOrderDao().upsert(updatedOrder)
                db.pendingPushDao().insert(
                    PendingPushEntity(
                        id = updatedOrder.id,
                        collection = "lab_orders",
                        documentId = updatedOrder.id,
                        clinicId = clinicId,
                        dataJson = "",
                        createdAt = now,
                        isDelete = false
                    )
                )

                val history = LabOrderHistoryEntity(
                    id = IdGenerator.generate("LOH_"),
                    labOrderId = updatedOrder.id,
                    clinicId = clinicId,
                    eventType = "DELIVERED",
                    cycleNumber = updatedOrder.remakeCount,
                    fieldChanged = "status",
                    oldValue = order.status,
                    newValue = "DELIVERED",
                    actorId = "system",
                    actorName = "System",
                    timestamp = now,
                    notes = "Automatically closed upon procedure completion"
                )
                if (labOrderRepository != null) {
                    labOrderRepository.insertLabHistoryAndOutbox(history)
                } else {
                    db.labOrderHistoryDao().insert(history)
                    db.pendingPushDao().insert(
                        PendingPushEntity(
                            id = "PUSH_LAB_HISTORY_${history.id}",
                            collection = "lab_order_history",
                            documentId = history.id,
                            clinicId = clinicId,
                            dataJson = "",
                            createdAt = now,
                            isDelete = false
                        )
                    )
                }
            }
        }
    }
}

enum class ScopeMatchResult {
    EXACT_MATCH,
    SUBSET,
    SUPERSET,
    PARTIAL_OVERLAP,
    DISJOINT
}
