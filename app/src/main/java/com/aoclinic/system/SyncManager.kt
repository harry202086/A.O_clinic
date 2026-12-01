package com.aoclinic.system

import com.aoclinic.BuildConfig
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.ExpenseRepository
import com.aoclinic.data.repo.MaintenanceRepository
import com.aoclinic.data.repo.MemoRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.DocumentSnapshot
import com.aoclinic.domain.ProcedureType
import com.aoclinic.domain.RecordStatus
import com.aoclinic.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import android.util.Log
import android.content.Context
import androidx.work.WorkManager
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.LabOrderRepository
import com.google.firebase.firestore.DocumentChange
import javax.inject.Inject
import javax.inject.Singleton
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class SyncStatus {
    SYNCED,         
    FIREBASE_ERROR, 
    NO_INTERNET     
}

@Singleton
class SyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    val authManager: AuthManager,
    private val sessionManager: SessionManager,
    private val networkMonitor: NetworkMonitor,
    private val dbInstance: AppDatabase,
    private val db: FirebaseFirestore,
    private val pendingPushDao: PendingPushDao,
    private val patientRepository: PatientRepository,
    private val clinicalRepository: ClinicalRepository,
    private val mediaRepoLazy: Lazy<ClinicalMediaRepository>,
    private val labOrderRepository: LabOrderRepository,
    private val appointmentRepository: AppointmentRepository,
    private val expenseRepository: ExpenseRepository,
    private val memoRepository: MemoRepository,
    private val priceListRepository: PriceListRepository,
    private val maintenanceRepository: MaintenanceRepository,
    private val mediaManager: MediaStoreManager
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    var deviceId: String = "unknown_device"
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeListeners = mutableListOf<ListenerRegistration>()
    private var currentActiveClinicId: String? = null
    private var currentActiveUid: String? = null

    private val quiescenceMutex = Mutex()
    private val isRestoreQuiesced = AtomicBoolean(false)
    private val activePushCount = AtomicInteger(0)

    fun isQuiesced(): Boolean = isRestoreQuiesced.get()

    suspend fun enterRestoreQuiescence() {
        quiescenceMutex.withLock {
            isRestoreQuiesced.set(true)
        }
        teardownClinicSync()
        try {
            WorkManager.getInstance(context).cancelUniqueWork("sync_retry")
        } catch (e: Exception) {
            Log.e("SyncManager", "Failed to cancel sync_retry work during quiescence", e)
        }
        awaitSyncQuiescence()
    }

    suspend fun awaitSyncQuiescence() = withContext(Dispatchers.IO) {
        while (activePushCount.get() > 0) {
            delay(50)
        }
    }

    fun exitRestoreQuiescence() {
        isRestoreQuiesced.set(false)
    }

    suspend fun eraseAllClinicData(clinicId: String) {
        // No-op or clear collections if needed
    }

    private val _syncStatus = MutableStateFlow(SyncStatus.SYNCED)
    val syncStatus = _syncStatus.asStateFlow()
    
    val isSynced = _syncStatus.map { it == SyncStatus.SYNCED }
        .stateIn(applicationScope, SharingStarted.Eagerly, true)

    private var isOnline = true

    init {
    }

    fun startRealtimeSync() {
        // 1. Sync work trigger based on canonical session readiness
        applicationScope.launch {
            sessionManager.session.collect { session ->
                val newClinicId = if (session.isAuthorized) session.activeClinicId else null
                val newUid = if (session.isAuthorized) session.uid else null

                val sessionChanged = newClinicId != null &&
                        newUid != null &&
                        (newClinicId != currentActiveClinicId || newUid != currentActiveUid)
                
                if (sessionChanged) {
                    Log.i("SyncManager", "Canonical Session READY: Starting sync & recovery for uid='$newUid' clinicId='$newClinicId'")
                    
                    if (newUid.isNotBlank()) {
                        pendingPushDao.requeueBlockedForSession(newUid, newClinicId)
                    }

                    if (currentActiveClinicId != null) {
                        Log.d("SyncManager", "Teardown old clinic data for clinicId='$currentActiveClinicId'")
                        maintenanceRepository.clearLocalData()
                    }
                    
                    currentActiveClinicId = newClinicId
                    currentActiveUid = newUid
                    setupClinicListeners(newClinicId)
                    
                    // Trigger outbox sync once session is authorized
                    if (isOnline && !isRestoreQuiesced.get()) {
                        SyncWorker.enqueue(context)
                    }
                } else if (newClinicId == null && currentActiveClinicId != null) {
                    Log.i("SyncManager", "Session NO LONGER AUTHORIZED: Stopping sync for clinicId='$currentActiveClinicId'")
                    teardownClinicSync()
                    currentActiveClinicId = null
                } else {
                    Log.v("SyncManager", "Session state update (No sync change): state=${session.sessionState}, authorized=${session.isAuthorized}")
                }
            }
        }

        // 2. Network connectivity monitoring
        applicationScope.launch {
            networkMonitor.isOnline.collect { online ->
                isOnline = online
                if (online) {
                    updateStatus(SyncStatus.SYNCED)
                    
                    // If online and authorized, trigger outbox sync
                    if (!currentActiveClinicId.isNullOrBlank() && !isRestoreQuiesced.get()) {
                        SyncWorker.enqueue(context)
                    }
                } else {
                    updateStatus(SyncStatus.NO_INTERNET)
                }
            }
        }
    }

    private fun updateStatus(newStatus: SyncStatus) {
        _syncStatus.value = newStatus
    }

    private fun teardownClinicSync() {
        activeListeners.forEach { it.remove() }
        activeListeners.clear()
        Log.d("SyncManager", "Clinic listeners removed")
    }

    private fun setupClinicListeners(clinicId: String) {
        if (isRestoreQuiesced.get()) return
        teardownClinicSync()
        
        Log.i("SyncManager", "Registering listeners for clinicId='$clinicId'")

        val collections = listOf(
            "patients", "appointments", "visits",
            "tooth_records", "ledger_entries",
            "lab_orders", "expenses", "memos",
            "price_list", "medical_reports", "media",
            "treatment_cases", "treatment_recommendations",
            "lab_order_history", "lab_order_visits",
            "clinical_facts", "canonical_clinical_findings", "canonical_tooth_states",
            "canonical_treatment_plans", "canonical_plan_options", "canonical_option_groups",
            "canonical_plan_phases", "canonical_planned_treatments",
            "patient_allergies", "patient_allergy_history",
            "patient_medications", "patient_medication_history",
            "patient_conditions", "patient_condition_history",
            "patient_risks", "patient_risk_history",
            "patient_surgical_history", "patient_surgical_history_history"
        )

        collections.forEach { collectionName ->
            val listener = db.collection("clinics").document(clinicId).collection(collectionName)
                .addSnapshotListener { snapshots, e ->
                    if (e != null) {
                        Log.e("SyncManager", "Listener failed for $collectionName: ${e.message}", e)
                        if (isOnline) updateStatus(SyncStatus.FIREBASE_ERROR)
                        return@addSnapshotListener
                    }
                    
                    updateStatus(SyncStatus.SYNCED)

                    snapshots?.let { docs ->
                        applicationScope.launch {
                            docs.documentChanges.forEach { change ->
                                try {
                                    if (change.document.metadata.hasPendingWrites()) {
                                        return@forEach
                                    }
                                    val doc = change.document
                                    val docId = doc.id
                                    val serverVersion = doc.getLong("version") ?: 0L
                                    val deleted = doc.getBoolean("deleted") ?: doc.getBoolean("isDeleted") ?: false

                                    when (collectionName) {
                                        "patients" -> {
                                            val remote = doc.toObject(PatientEntity::class.java).copy(id = docId)
                                            val local = dbInstance.patientDao().getByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.patientDao().upsert(remote)
                                            }
                                        }
                                        "ledger_entries" -> {
                                            val remote = doc.toObject(LedgerEntry::class.java).copy(id = docId)
                                            val normalized = remote.copy(
                                                amountPiastres = Piastres.resolve(remote.amount, remote.amountPiastres),
                                                labFeePiastres = Piastres.resolve(remote.labFee, remote.labFeePiastres)
                                            )
                                            val local = dbInstance.ledgerDao().getById(docId)
                                            if (local == null || normalized.version >= local.version) {
                                                dbInstance.ledgerDao().upsert(normalized)
                                            }
                                        }
                                        "tooth_records" -> {
                                            val remote = parseToothRecord(doc, docId, clinicId)
                                            val local = dbInstance.toothRecordDao().getByIdOnce(docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.toothRecordDao().upsert(remote)
                                            }
                                        }
                                        "visits" -> {
                                            val remote = doc.toObject(VisitEntity::class.java).copy(id = docId)
                                            val local = dbInstance.visitDao().getByIdOnce(docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.visitDao().upsert(remote)
                                            }
                                        }
                                        "appointments" -> {
                                            val remote = doc.toObject(AppointmentEntity::class.java).copy(id = docId)
                                            val local = dbInstance.appointmentDao().getByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.appointmentDao().upsert(remote)
                                            }
                                        }
                                        "expenses" -> {
                                            val remote = doc.toObject(ExpenseEntity::class.java).copy(id = docId)
                                            val normalized = remote.copy(
                                                amountPiastres = Piastres.resolve(remote.amount, remote.amountPiastres)
                                            )
                                            val local = dbInstance.expenseDao().getByIdOnce(clinicId, docId)
                                            if (local == null || normalized.version >= local.version) {
                                                dbInstance.expenseDao().upsert(normalized)
                                            }
                                        }
                                        "lab_orders" -> {
                                            val remote = doc.toObject(LabOrderEntity::class.java).copy(id = docId)
                                            val normalized = remote.copy(
                                                costPiastres = if (remote.costPiastres == null && remote.cost != null) Piastres.fromPounds(remote.cost) else remote.costPiastres
                                            )
                                            val local = dbInstance.labOrderDao().getByIdOnce(docId)
                                            if (local == null || normalized.version >= local.version) {
                                                dbInstance.labOrderDao().upsert(normalized)
                                            }
                                        }
                                        "memos" -> {
                                            val remote = doc.toObject(MemoEntity::class.java).copy(id = docId)
                                            val local = dbInstance.memoDao().getByIdOnce(docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.memoDao().upsert(remote)
                                            }
                                        }
                                        "price_list" -> {
                                            val remote = doc.toObject(PriceListEntity::class.java).copy(id = docId)
                                            val normalized = remote.copy(
                                                pricePiastres = Piastres.resolve(remote.price, remote.pricePiastres)
                                            )
                                            val local = dbInstance.priceListDao().getByIdOnce(docId)
                                            if (local == null || normalized.version >= local.version) {
                                                dbInstance.priceListDao().upsert(normalized)
                                            }
                                        }
                                        "medical_reports" -> {
                                            val remote = doc.toObject(MedicalReportEntity::class.java).copy(id = docId)
                                            val local = dbInstance.medicalReportDao().getByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.medicalReportDao().upsert(remote)
                                            }
                                        }
                                        "media" -> {
                                            val remote = doc.toObject(MediaEntity::class.java).copy(id = docId)
                                            val local = dbInstance.mediaDao().getAllOnce(clinicId).find { it.id == docId }
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.mediaDao().upsert(remote)
                                                if (!remote.isDeleted && remote.fileName.isNotBlank() && remote.visitId.isNotBlank()) {
                                                    if (BuildConfig.MEDIA_CLOUD_UPLOAD_ENABLED) {
                                                        applicationScope.launch {
                                                            mediaManager.downloadFromCloud(clinicId, remote.visitId, remote.fileName)
                                                        }
                                                    } else {
                                                        Log.i("SyncManager", "Media binary cloud download skipped via BuildConfig.MEDIA_CLOUD_UPLOAD_ENABLED for ${remote.fileName}")
                                                    }
                                                }
                                            }
                                        }
                                        "treatment_cases" -> {
                                            val remote = doc.toObject(TreatmentCaseEntity::class.java).copy(id = docId)
                                            val local = dbInstance.treatmentCaseDao().getByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.treatmentCaseDao().upsert(remote)
                                            }
                                        }
                                        "treatment_recommendations" -> {
                                            val remote = doc.toObject(TreatmentRecommendationEntity::class.java).copy(id = docId)
                                            val local = dbInstance.treatmentRecommendationDao().getByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.treatmentRecommendationDao().upsert(remote)
                                            }
                                        }
                                        "clinical_facts" -> {
                                            val remote = doc.toObject(ClinicalFactEntity::class.java).copy(id = docId)
                                            val local = dbInstance.clinicalFactDao().getFactByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.clinicalFactDao().insertFact(remote)
                                            }
                                        }
                                        "canonical_clinical_findings" -> {
                                            val remote = doc.toObject(CanonicalClinicalFindingEntity::class.java).copy(id = docId)
                                            val local = dbInstance.canonicalProcedureDao().getFindingByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.canonicalProcedureDao().upsertFinding(remote)
                                            }
                                        }
                                        "canonical_tooth_states" -> {
                                            val remote = doc.toObject(CanonicalToothStateEntity::class.java).copy(id = docId)
                                            val local = dbInstance.canonicalProcedureDao().getToothStateByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.canonicalProcedureDao().upsertToothState(remote)
                                            }
                                        }
                                        "canonical_treatment_plans" -> {
                                            val remote = doc.toObject(CanonicalTreatmentPlanEntity::class.java).copy(id = docId)
                                            val local = dbInstance.treatmentPlanningDao().getPlanByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.treatmentPlanningDao().upsertPlan(remote)
                                            } else if (remote.version >= local.version) {
                                                if (local.status == remote.status) {
                                                    dbInstance.treatmentPlanningDao().upsertPlan(remote)
                                                } else {
                                                    val validation = TreatmentPlanTransitionValidator.validate(local.status, remote.status)
                                                    if (validation is TransitionValidationResult.Valid) {
                                                        dbInstance.treatmentPlanningDao().upsertPlan(remote)
                                                    } else {
                                                        Log.w("SyncManager", "Rejected illegal remote transition for plan ${remote.id}: ${local.status} -> ${remote.status}")
                                                    }
                                                }
                                            }
                                        }
                                        "canonical_plan_options" -> {
                                            val remote = doc.toObject(CanonicalPlanOptionEntity::class.java).copy(id = docId)
                                            val local = dbInstance.treatmentPlanningDao().getOptionByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.treatmentPlanningDao().upsertOption(remote)
                                            }
                                        }
                                        "canonical_option_groups" -> {
                                            val remote = doc.toObject(CanonicalOptionGroupEntity::class.java).copy(id = docId)
                                            val local = dbInstance.treatmentPlanningDao().getGroupByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.treatmentPlanningDao().upsertGroup(remote)
                                            }
                                        }
                                        "canonical_plan_phases" -> {
                                            val remote = doc.toObject(CanonicalPlanPhaseEntity::class.java).copy(id = docId)
                                            val local = dbInstance.treatmentPlanningDao().getPhaseByIdOnce(clinicId, docId)
                                            if (local == null || remote.version >= local.version) {
                                                dbInstance.treatmentPlanningDao().upsertPhase(remote)
                                            }
                                        }
                                        "canonical_planned_treatments" -> {
                                            val remote = doc.toObject(CanonicalPlannedTreatmentEntity::class.java).copy(id = docId)
                                            if (remote.performedProcedureId != null || remote.status == PlannedTreatmentStatus.EXECUTED) {
                                                Log.w("SyncManager", "Rejected remote planned treatment ${remote.id}: EXECUTED / performedProcedureId not allowed in current phase")
                                            } else {
                                                val local = dbInstance.treatmentPlanningDao().getPlannedTreatmentByIdOnce(clinicId, docId)
                                                if (local == null) {
                                                    dbInstance.treatmentPlanningDao().upsertPlannedTreatment(remote)
                                                } else if (remote.version >= local.version) {
                                                    if (local.status == remote.status) {
                                                        dbInstance.treatmentPlanningDao().upsertPlannedTreatment(remote)
                                                    } else {
                                                        val validation = PlannedTreatmentTransitionValidator.validate(local.status, remote.status)
                                                        if (validation is TransitionValidationResult.Valid) {
                                                            dbInstance.treatmentPlanningDao().upsertPlannedTreatment(remote)
                                                        } else {
                                                            Log.w("SyncManager", "Rejected illegal remote transition for planned treatment ${remote.id}: ${local.status} -> ${remote.status}")
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        "patient_allergies" -> {
                                            val remote = doc.toObject(PatientAllergyEntity::class.java).copy(id = docId)
                                            val local = dbInstance.patientAllergyDao().getByIdOnce(clinicId, docId)
                                            val copyId = allergyConflictCopyId(remote)
                                            val existingAtCopyId = dbInstance.patientAllergyDao().getByIdOnce(clinicId, copyId)
                                            when (decideAllergyPull(local, remote, clinicId, existingAtCopyId)) {
                                                AllergyPullAction.INSERT, AllergyPullAction.REPLACE -> {
                                                    dbInstance.patientAllergyDao().upsert(remote)
                                                }
                                                AllergyPullAction.CONFLICT_COPY -> {
                                                    val conflictRecord = buildAllergyConflictCopy(remote, copyId)
                                                    dbInstance.patientAllergyDao().upsert(conflictRecord)
                                                }
                                                AllergyPullAction.IGNORE, AllergyPullAction.IGNORE_METADATA_ONLY -> {}
                                                AllergyPullAction.IGNORE_CLINIC_MISMATCH -> {
                                                    Log.w("SyncManager", "Ignored allergy pull due to clinic mismatch for doc $docId")
                                                }
                                                AllergyPullAction.ID_COLLISION -> {
                                                    Log.e("SyncManager", "ID collision during allergy conflict copy for doc $docId")
                                                }
                                            }
                                        }
                                        "patient_allergy_history" -> {
                                            val remote = doc.toObject(PatientAllergyHistoryEntity::class.java).copy(id = docId)
                                            val historyList = dbInstance.patientAllergyDao().historyForergyOnce(clinicId, remote.allergyId)
                                            val existing = historyList.find { it.id == docId }
                                            if (existing == null) {
                                                dbInstance.patientAllergyDao().upsertHistory(remote)
                                            } else {
                                                if (existing != remote) {
                                                    val integrityConflict = remote.copy(
                                                        id = "ALG_CONFLICT_HIST_${remote.id}_${System.currentTimeMillis()}",
                                                        notes = "INTEGRITY_CONFLICT: History ID ${remote.id} arrived with differing payload."
                                                    )
                                                    dbInstance.patientAllergyDao().upsertHistory(integrityConflict)
                                                }
                                            }
                                        }
                                        "patient_medications" -> {
                                            val remote = doc.toObject(PatientMedicationEntity::class.java).copy(id = docId)
                                            val local = dbInstance.patientMedicationDao().getByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.patientMedicationDao().upsert(remote)
                                            } else {
                                                when {
                                                    remote.revisionId == local.revisionId -> {
                                                        // Case 1: Same revision (idempotent no-op)
                                                    }
                                                    remote.parentRevisionId == local.revisionId -> {
                                                        // Case 2: Remote causal successor
                                                        dbInstance.patientMedicationDao().upsert(remote)
                                                    }
                                                    local.parentRevisionId == remote.revisionId -> {
                                                        // Case 3: Local causal successor
                                                        // retain local
                                                    }
                                                    else -> {
                                                        val history = dbInstance.patientMedicationDao().historyForMedicationOnce(clinicId, docId)
                                                        val commonAncestor = computeMedicationCommonAncestor(history, local.revisionId, remote.revisionId)
                                                        val conflict = PatientMedicationConflictEntity(
                                                            id = IdGenerator.generate("MED_CONF_"),
                                                            clinicId = clinicId,
                                                            patientId = local.patientId,
                                                            medicationId = docId,
                                                            localRevisionId = local.revisionId,
                                                            remoteRevisionId = remote.revisionId,
                                                            commonAncestorRevisionId = commonAncestor,
                                                            sourceDeviceId = remote.sourceDeviceId,
                                                            conflictState = "PENDING",
                                                            localMedicationName = local.medicationName,
                                                            localDose = local.dose,
                                                            localUnit = local.unit,
                                                            localRoute = local.route,
                                                            localFrequency = local.frequency,
                                                            localIndication = local.indication,
                                                            localStartDate = local.startDate,
                                                            localStopDate = local.stopDate,
                                                            localStatus = local.status,
                                                            localNotes = local.notes,
                                                            localVerificationState = local.verificationState,
                                                            localProvenanceSource = local.provenanceSource,
                                                            conflictingMedicationName = remote.medicationName,
                                                            conflictingDose = remote.dose,
                                                            conflictingUnit = remote.unit,
                                                            conflictingRoute = remote.route,
                                                            conflictingFrequency = remote.frequency,
                                                            conflictingIndication = remote.indication,
                                                            conflictingStartDate = remote.startDate,
                                                            conflictingStopDate = remote.stopDate,
                                                            conflictingStatus = remote.status,
                                                            conflictingNotes = remote.notes,
                                                            conflictingVerificationState = remote.verificationState,
                                                            conflictingProvenanceSource = remote.provenanceSource,
                                                            createdAt = System.currentTimeMillis()
                                                        )
                                                        dbInstance.patientMedicationDao().upsertConflict(conflict)
                                                    }
                                                }
                                            }
                                        }
                                        "patient_medication_history" -> {
                                            val remote = doc.toObject(PatientMedicationHistoryEntity::class.java).copy(id = docId)
                                            val historyList = dbInstance.patientMedicationDao().historyForMedicationOnce(clinicId, remote.medicationId)
                                            val existing = historyList.find { it.id == docId }
                                            if (existing == null) {
                                                dbInstance.patientMedicationDao().upsertHistory(remote)
                                            } else {
                                                if (existing != remote) {
                                                    val integrityConflict = remote.copy(
                                                        id = "MED_CONFLICT_HIST_${remote.id}_${System.currentTimeMillis()}",
                                                        notes = "INTEGRITY_CONFLICT: History ID ${remote.id} arrived with differing payload."
                                                    )
                                                    dbInstance.patientMedicationDao().upsertHistory(integrityConflict)
                                                }
                                            }
                                        }
                                        "patient_conditions" -> {
                                            val remote = doc.toObject(PatientConditionEntity::class.java).copy(id = docId)
                                            val local = dbInstance.patientConditionDao().getByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.patientConditionDao().upsert(remote)
                                            } else {
                                                when {
                                                    remote.revisionId == local.revisionId -> {}
                                                    remote.parentRevisionId == local.revisionId -> {
                                                        dbInstance.patientConditionDao().upsert(remote)
                                                    }
                                                    local.parentRevisionId == remote.revisionId -> {}
                                                    else -> {
                                                        val history = dbInstance.patientConditionDao().historyForConditionOnce(clinicId, docId)
                                                        val commonAncestor = computeConditionCommonAncestor(history, local.revisionId, remote.revisionId)
                                                        val conflict = PatientConditionConflictEntity(
                                                            id = IdGenerator.generate("COND_CONF_"),
                                                            clinicId = clinicId,
                                                            patientId = local.patientId,
                                                            conditionId = docId,
                                                            localRevisionId = local.revisionId,
                                                            remoteRevisionId = remote.revisionId,
                                                            commonAncestorRevisionId = commonAncestor,
                                                            sourceDeviceId = remote.sourceDeviceId,
                                                            conflictState = "PENDING",
                                                            localConditionName = local.conditionName,
                                                            localClinicalStatus = local.clinicalStatus,
                                                            localVerificationStatus = local.verificationStatus,
                                                            localSeverity = local.severity,
                                                            localOnsetDate = local.onsetDate,
                                                            localAbatementDate = local.abatementDate,
                                                            localNotes = local.notes,
                                                            localProvenanceSource = local.provenanceSource,
                                                            conflictingConditionName = remote.conditionName,
                                                            conflictingClinicalStatus = remote.clinicalStatus,
                                                            conflictingVerificationStatus = remote.verificationStatus,
                                                            conflictingSeverity = remote.severity,
                                                            conflictingOnsetDate = remote.onsetDate,
                                                            conflictingAbatementDate = remote.abatementDate,
                                                            conflictingNotes = remote.notes,
                                                            conflictingProvenanceSource = remote.provenanceSource,
                                                            createdAt = System.currentTimeMillis()
                                                        )
                                                        dbInstance.patientConditionDao().upsertConflict(conflict)
                                                    }
                                                }
                                            }
                                        }
                                        "patient_condition_history" -> {
                                            val remote = doc.toObject(PatientConditionHistoryEntity::class.java).copy(id = docId)
                                            val historyList = dbInstance.patientConditionDao().historyForConditionOnce(clinicId, remote.conditionId)
                                            val existing = historyList.find { it.id == docId }
                                            if (existing == null) {
                                                dbInstance.patientConditionDao().upsertHistory(remote)
                                            }
                                        }
                                        "patient_risks" -> {
                                            val remote = doc.toObject(PatientRiskEntity::class.java).copy(id = docId)
                                            val local = dbInstance.patientRiskDao().getByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.patientRiskDao().upsert(remote)
                                            } else {
                                                when {
                                                    remote.revisionId == local.revisionId -> {}
                                                    remote.parentRevisionId == local.revisionId -> {
                                                        dbInstance.patientRiskDao().upsert(remote)
                                                    }
                                                    local.parentRevisionId == remote.revisionId -> {}
                                                    else -> {
                                                        val history = dbInstance.patientRiskDao().historyForRiskOnce(clinicId, docId)
                                                        val commonAncestor = computeRiskCommonAncestor(history, local.revisionId, remote.revisionId)
                                                        val conflict = PatientRiskConflictEntity(
                                                            id = IdGenerator.generate("RISK_CONF_"),
                                                            clinicId = clinicId,
                                                            patientId = local.patientId,
                                                            riskId = docId,
                                                            localRevisionId = local.revisionId,
                                                            remoteRevisionId = remote.revisionId,
                                                            commonAncestorRevisionId = commonAncestor,
                                                            sourceDeviceId = remote.sourceDeviceId,
                                                            conflictState = "PENDING",
                                                            localRiskName = local.riskName,
                                                            localClinicalStatus = local.clinicalStatus,
                                                            localVerificationStatus = local.verificationStatus,
                                                            localSeverity = local.severity,
                                                            localRiskCategory = local.riskCategory,
                                                            localOnsetDate = local.onsetDate,
                                                            localClearanceDate = local.clearanceDate,
                                                            localNotes = local.notes,
                                                            localProvenanceSource = local.provenanceSource,
                                                            conflictingRiskName = remote.riskName,
                                                            conflictingClinicalStatus = remote.clinicalStatus,
                                                            conflictingVerificationStatus = remote.verificationStatus,
                                                            conflictingSeverity = remote.severity,
                                                            conflictingRiskCategory = remote.riskCategory,
                                                            conflictingOnsetDate = remote.onsetDate,
                                                            conflictingClearanceDate = remote.clearanceDate,
                                                            conflictingNotes = remote.notes,
                                                            conflictingProvenanceSource = remote.provenanceSource,
                                                            createdAt = System.currentTimeMillis()
                                                        )
                                                        dbInstance.patientRiskDao().upsertConflict(conflict)
                                                    }
                                                }
                                            }
                                        }
                                        "patient_risk_history" -> {
                                            val remote = doc.toObject(PatientRiskHistoryEntity::class.java).copy(id = docId)
                                            val historyList = dbInstance.patientRiskDao().historyForRiskOnce(clinicId, remote.riskId)
                                            val existing = historyList.find { it.id == docId }
                                            if (existing == null) {
                                                dbInstance.patientRiskDao().upsertHistory(remote)
                                            }
                                        }
                                        "patient_surgical_history" -> {
                                            val remote = doc.toObject(PatientSurgicalHistoryEntity::class.java).copy(id = docId)
                                            val local = dbInstance.patientSurgicalHistoryDao().getByIdOnce(clinicId, docId)
                                            if (local == null) {
                                                dbInstance.patientSurgicalHistoryDao().upsert(remote)
                                            } else {
                                                when {
                                                    remote.revisionId == local.revisionId -> {}
                                                    remote.parentRevisionId == local.revisionId -> {
                                                        dbInstance.patientSurgicalHistoryDao().upsert(remote)
                                                    }
                                                    local.parentRevisionId == remote.revisionId -> {}
                                                    else -> {
                                                        val history = dbInstance.patientSurgicalHistoryDao().historyForSurgicalHistoryOnce(clinicId, docId)
                                                        val commonAncestor = computeSurgicalHistoryCommonAncestor(history, local.revisionId, remote.revisionId)
                                                        val conflict = PatientSurgicalHistoryConflictEntity(
                                                            id = IdGenerator.generate("SURG_CONF_"),
                                                            clinicId = clinicId,
                                                            patientId = local.patientId,
                                                            surgicalHistoryId = docId,
                                                            localRevisionId = local.revisionId,
                                                            remoteRevisionId = remote.revisionId,
                                                            commonAncestorRevisionId = commonAncestor,
                                                            sourceDeviceId = remote.sourceDeviceId,
                                                            conflictState = "PENDING",
                                                            localProcedureName = local.procedureName,
                                                            localBodySite = local.bodySite,
                                                            localDatePrecision = local.datePrecision,
                                                            localEventDate = local.eventDate,
                                                            localEventYear = local.eventYear,
                                                            localApproximateDateText = local.approximateDateText,
                                                            localAgeAtEvent = local.ageAtEvent,
                                                            localAgeRangeStart = local.ageRangeStart,
                                                            localAgeRangeEnd = local.ageRangeEnd,
                                                            localFacilityName = local.facilityName,
                                                            localSurgeonName = local.surgeonName,
                                                            localIndication = local.indication,
                                                            localOutcome = local.outcome,
                                                            localComplications = local.complications,
                                                            localNotes = local.notes,
                                                            localVerificationStatus = local.verificationStatus,
                                                            localProvenanceSource = local.provenanceSource,
                                                            conflictingProcedureName = remote.procedureName,
                                                            conflictingBodySite = remote.bodySite,
                                                            conflictingDatePrecision = remote.datePrecision,
                                                            conflictingEventDate = remote.eventDate,
                                                            conflictingEventYear = remote.eventYear,
                                                            conflictingApproximateDateText = remote.approximateDateText,
                                                            conflictingAgeAtEvent = remote.ageAtEvent,
                                                            conflictingAgeRangeStart = remote.ageRangeStart,
                                                            conflictingAgeRangeEnd = remote.ageRangeEnd,
                                                            conflictingFacilityName = remote.facilityName,
                                                            conflictingSurgeonName = remote.surgeonName,
                                                            conflictingIndication = remote.indication,
                                                            conflictingOutcome = remote.outcome,
                                                            conflictingComplications = remote.complications,
                                                            conflictingNotes = remote.notes,
                                                            conflictingVerificationStatus = remote.verificationStatus,
                                                            conflictingProvenanceSource = remote.provenanceSource,
                                                            createdAt = System.currentTimeMillis()
                                                        )
                                                        dbInstance.patientSurgicalHistoryDao().upsertConflict(conflict)
                                                    }
                                                }
                                            }
                                        }
                                        "patient_surgical_history_history" -> {
                                            val remote = doc.toObject(PatientSurgicalHistoryHistoryEntity::class.java).copy(id = docId)
                                            val historyList = dbInstance.patientSurgicalHistoryDao().historyForSurgicalHistoryOnce(clinicId, remote.surgicalHistoryId)
                                            val existing = historyList.find { it.id == docId }
                                            if (existing == null) {
                                                dbInstance.patientSurgicalHistoryDao().upsertHistory(remote)
                                            }
                                        }
                                    }
                                } catch (e: Exception) {
                                    Log.e("SyncManager", "Failed to apply remote change for $collectionName/${change.document.id}: ${e.message}", e)
                                }
                            }
                        }
                    }
                }
            activeListeners.add(listener)
        }
    }

    private fun parseToothRecord(doc: DocumentSnapshot, docId: String, clinicId: String): ToothRecordEntity {
        val visitId = doc.getString("visitId") ?: ""
        val caseId = doc.getString("caseId")
        val objectiveId = doc.getString("objectiveId")
        val groupId = doc.getString("groupId")
        val toothNumber = doc.getLong("toothNumber")?.toInt() ?: 0
        val procTypeStr = doc.getString("procedureType") ?: "FILLING"
        val procType = try { ProcedureType.valueOf(procTypeStr) } catch (_: Exception) { ProcedureType.FILLING }
        val statusStr = doc.getString("status") ?: "ACTIVE"
        val status = try { RecordStatus.valueOf(statusStr) } catch (_: Exception) { RecordStatus.ACTIVE }
        val detailsJson = doc.getString("detailsJson") ?: "{}"
        val cost = doc.getDouble("cost") ?: 0.0
        val costPiastresLong = doc.getLong("costPiastres") ?: 0L
        val discount = doc.getDouble("discount") ?: 0.0
        val discountPiastresLong = doc.getLong("discountPiastres") ?: 0L
        val doctorId = doc.getString("doctorId") ?: ""
        val doctorName = doc.getString("doctorName") ?: ""
        val doctorShareAmount = doc.getDouble("doctorShareAmount") ?: 0.0
        val symptomsJson = doc.getString("symptomsJson") ?: "{}"
        val snapshotPrice = doc.getDouble("snapshotPrice") ?: 0.0
        val snapshotPricePiastresLong = doc.getLong("snapshotPricePiastres") ?: 0L
        val snapshotVariant = doc.getString("snapshotVariant") ?: "DEFAULT"
        val refund = doc.getDouble("refund") ?: 0.0
        val refundPiastresLong = doc.getLong("refundPiastres") ?: 0L
        val isClosed = doc.getBoolean("closed") ?: doc.getBoolean("isClosed") ?: false
        val totalCost = doc.getDouble("totalCost") ?: cost
        val totalCostPiastresLong = doc.getLong("totalCostPiastres") ?: 0L
        val amountPaid = doc.getDouble("amountPaid") ?: 0.0
        val amountPaidPiastresLong = doc.getLong("amountPaidPiastres") ?: 0L
        val creationTimestamp = doc.getLong("creationTimestamp") ?: 0L
        val syncStatus = doc.getString("syncStatus") ?: "SYNCED"
        val lastModifiedBy = doc.getString("lastModifiedBy") ?: ""
        val generation = doc.getLong("generation")?.toInt() ?: 0
        val updatedAt = doc.getLong("updatedAt") ?: 0L
        val version = doc.getLong("version") ?: 1L
        val isDeleted = doc.getBoolean("deleted") ?: doc.getBoolean("isDeleted") ?: false

        return ToothRecordEntity(
            id = docId,
            visitId = visitId,
            caseId = caseId,
            clinicId = clinicId,
            objectiveId = objectiveId,
            groupId = groupId,
            toothNumber = toothNumber,
            procedureType = procType,
            status = status,
            detailsJson = detailsJson,
            cost = cost,
            costPiastres = Piastres.resolve(cost, costPiastresLong),
            discount = discount,
            discountPiastres = Piastres.resolve(discount, discountPiastresLong),
            doctorId = doctorId,
            doctorName = doctorName,
            doctorShareAmount = doctorShareAmount,
            symptomsJson = symptomsJson,
            snapshotPrice = snapshotPrice,
            snapshotPricePiastres = Piastres.resolve(snapshotPrice, snapshotPricePiastresLong),
            snapshotVariant = snapshotVariant,
            refund = refund,
            refundPiastres = Piastres.resolve(refund, refundPiastresLong),
            isClosed = isClosed,
            totalCost = totalCost,
            totalCostPiastres = Piastres.resolve(totalCost, totalCostPiastresLong),
            amountPaid = amountPaid,
            amountPaidPiastres = Piastres.resolve(amountPaid, amountPaidPiastresLong),
            creationTimestamp = creationTimestamp,
            syncStatus = syncStatus,
            lastModifiedBy = lastModifiedBy,
            generation = generation,
            updatedAt = updatedAt,
            version = version,
            isDeleted = isDeleted
        )
    }

    suspend fun pushPatient(entity: PatientEntity, targetClinicId: String? = null) = pushToCloud("patients", entity.id, entity, targetClinicId)
    suspend fun pushAppointment(entity: AppointmentEntity, targetClinicId: String? = null) = pushToCloud("appointments", entity.id, entity, targetClinicId)
    suspend fun pushVisit(entity: VisitEntity, targetClinicId: String? = null) = pushToCloud("visits", entity.id, entity, targetClinicId)
    suspend fun pushToothRecord(entity: ToothRecordEntity, targetClinicId: String? = null) = pushToCloud("tooth_records", entity.id, entity, targetClinicId)
    suspend fun pushLabOrder(entity: LabOrderEntity, targetClinicId: String? = null) = pushToCloud("lab_orders", entity.id, entity, targetClinicId)
    suspend fun pushExpense(entity: ExpenseEntity, targetClinicId: String? = null) = pushToCloud("expenses", entity.id, entity, targetClinicId)
    suspend fun pushMemo(entity: MemoEntity, targetClinicId: String? = null) = pushToCloud("memos", entity.id, entity, targetClinicId)
    suspend fun pushPrice(entity: PriceListEntity, targetClinicId: String? = null) = pushToCloud("price_list", entity.id, entity, targetClinicId)
    suspend fun pushAuditLog(entity: AuditLogEntity, targetClinicId: String? = null) = pushToCloud("audit_logs", entity.id, entity, targetClinicId)
    suspend fun pushLedgerEntry(entity: LedgerEntry, targetClinicId: String? = null) = pushToCloud("ledger_entries", entity.id, entity, targetClinicId)
    suspend fun pushMedicalReport(entity: MedicalReportEntity, targetClinicId: String? = null) = pushToCloud("medical_reports", entity.id, entity, targetClinicId)
    suspend fun pushMedia(entity: MediaEntity, targetClinicId: String? = null) {
        val clinicId = targetClinicId ?: sessionManager.session.value.activeClinicId
        if (entity.isDeleted) {
            pushToCloud("media", entity.id, entity, targetClinicId, isDelete = true)
            if (BuildConfig.MEDIA_CLOUD_UPLOAD_ENABLED && clinicId.isNotBlank() && entity.visitId.isNotBlank() && entity.fileName.isNotBlank()) {
                mediaManager.deleteFromCloud(clinicId, entity.visitId, entity.fileName)
            }
            return
        }
        pushToCloud("media", entity.id, entity, targetClinicId)
        if (BuildConfig.MEDIA_CLOUD_UPLOAD_ENABLED && clinicId.isNotBlank() && entity.visitId.isNotBlank() && entity.fileName.isNotBlank()) {
            val success = mediaManager.uploadToCloud(clinicId, entity.visitId, entity.fileName)
            if (!success) {
                throw IllegalStateException("BINARY_UPLOAD_FAILED: Failed to upload media binary for ${entity.id}")
            }
        }
    }
    suspend fun pushCase(entity: TreatmentCaseEntity, targetClinicId: String? = null) = pushToCloud("treatment_cases", entity.id, entity, targetClinicId)
    suspend fun pushRecommendation(entity: TreatmentRecommendationEntity, targetClinicId: String? = null) = pushToCloud("treatment_recommendations", entity.id, entity, targetClinicId)
    suspend fun pushLabOrderHistory(entity: LabOrderHistoryEntity, targetClinicId: String? = null) = pushToCloud("lab_order_history", entity.id, entity, targetClinicId)
    suspend fun pushLabOrderVisit(entity: LabOrderVisitEntity, targetClinicId: String? = null) = pushToCloud("lab_order_visits", "${entity.labOrderId}_${entity.visitId}", entity, targetClinicId)
    suspend fun pushClinicalFact(entity: ClinicalFactEntity, targetClinicId: String? = null) = pushToCloud("clinical_facts", entity.id, entity, targetClinicId)
    suspend fun pushCanonicalFinding(entity: CanonicalClinicalFindingEntity, targetClinicId: String? = null) = pushToCloud("canonical_clinical_findings", entity.id, entity, targetClinicId)
    suspend fun pushCanonicalToothState(entity: CanonicalToothStateEntity, targetClinicId: String? = null) = pushToCloud("canonical_tooth_states", entity.id, entity, targetClinicId)
    suspend fun pushCanonicalTreatmentPlan(entity: CanonicalTreatmentPlanEntity, targetClinicId: String? = null) = pushToCloud("canonical_treatment_plans", entity.id, entity, targetClinicId)
    suspend fun pushCanonicalPlanOption(entity: CanonicalPlanOptionEntity, targetClinicId: String? = null) = pushToCloud("canonical_plan_options", entity.id, entity, targetClinicId)
    suspend fun pushCanonicalOptionGroup(entity: CanonicalOptionGroupEntity, targetClinicId: String? = null) = pushToCloud("canonical_option_groups", entity.id, entity, targetClinicId)
    suspend fun pushPatientMedication(entity: PatientMedicationEntity, targetClinicId: String? = null) = pushToCloud("patient_medications", entity.id, entity, targetClinicId)
    suspend fun pushPatientMedicationHistory(entity: PatientMedicationHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_medication_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientCondition(entity: PatientConditionEntity, targetClinicId: String? = null) = pushToCloud("patient_conditions", entity.id, entity, targetClinicId)
    suspend fun pushPatientConditionHistory(entity: PatientConditionHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_condition_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientRisk(entity: PatientRiskEntity, targetClinicId: String? = null) = pushToCloud("patient_risks", entity.id, entity, targetClinicId)
    suspend fun pushPatientRiskHistory(entity: PatientRiskHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_risk_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientSurgicalHistory(entity: PatientSurgicalHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_surgical_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientSurgicalHistoryHistory(entity: PatientSurgicalHistoryHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_surgical_history_history", entity.id, entity, targetClinicId)

    private fun computeSurgicalHistoryCommonAncestor(
        history: List<PatientSurgicalHistoryHistoryEntity>,
        localRevisionId: String,
        remoteRevisionId: String
    ): String? {
        val localAncestors = mutableSetOf<String>()
        var current: String? = localRevisionId
        val revToParent = history.associate { it.revisionId to it.parentRevisionId }
        
        var depth = 0
        while (current != null && depth < 100) {
            if (!localAncestors.add(current)) break
            current = revToParent[current]
            depth++
        }
        
        current = remoteRevisionId
        depth = 0
        val visitedRemote = mutableSetOf<String>()
        while (current != null && depth < 100) {
            if (!visitedRemote.add(current)) break
            if (localAncestors.contains(current)) {
                return current
            }
            current = revToParent[current]
            depth++
        }
        return null
    }

    private fun computeRiskCommonAncestor(
        history: List<PatientRiskHistoryEntity>,
        localRevisionId: String,
        remoteRevisionId: String
    ): String? {
        val localAncestors = mutableSetOf<String>()
        var current: String? = localRevisionId
        val revToParent = history.associate { it.revisionId to it.parentRevisionId }
        
        var depth = 0
        while (current != null && depth < 100) {
            if (!localAncestors.add(current)) break
            current = revToParent[current]
            depth++
        }
        
        current = remoteRevisionId
        depth = 0
        val visitedRemote = mutableSetOf<String>()
        while (current != null && depth < 100) {
            if (!visitedRemote.add(current)) break
            if (localAncestors.contains(current)) {
                return current
            }
            current = revToParent[current]
            depth++
        }
        return null
    }

    private fun computeConditionCommonAncestor(
        history: List<PatientConditionHistoryEntity>,
        localRevisionId: String,
        remoteRevisionId: String
    ): String? {
        val localAncestors = mutableSetOf<String>()
        var current: String? = localRevisionId
        val revToParent = history.associate { it.revisionId to it.parentRevisionId }
        
        var depth = 0
        while (current != null && depth < 100) {
            if (!localAncestors.add(current)) break
            current = revToParent[current]
            depth++
        }
        
        current = remoteRevisionId
        depth = 0
        val visitedRemote = mutableSetOf<String>()
        while (current != null && depth < 100) {
            if (!visitedRemote.add(current)) break
            if (localAncestors.contains(current)) {
                return current
            }
            current = revToParent[current]
            depth++
        }
        return null
    }

    private fun computeMedicationCommonAncestor(
        history: List<PatientMedicationHistoryEntity>,
        localRevisionId: String,
        remoteRevisionId: String
    ): String? {
        val localAncestors = mutableSetOf<String>()
        var current: String? = localRevisionId
        val revToParent = history.associate { it.revisionId to it.parentRevisionId }
        
        var depth = 0
        while (current != null && depth < 100) {
            if (!localAncestors.add(current)) break
            current = revToParent[current]
            depth++
        }
        
        current = remoteRevisionId
        depth = 0
        val visitedRemote = mutableSetOf<String>()
        while (current != null && depth < 100) {
            if (!visitedRemote.add(current)) break
            if (localAncestors.contains(current)) {
                return current
            }
            current = revToParent[current]
            depth++
        }
        return null
    }
    suspend fun pushCanonicalPlanPhase(entity: CanonicalPlanPhaseEntity, targetClinicId: String? = null) = pushToCloud("canonical_plan_phases", entity.id, entity, targetClinicId)
    suspend fun pushCanonicalPlannedTreatment(entity: CanonicalPlannedTreatmentEntity, targetClinicId: String? = null) = pushToCloud("canonical_planned_treatments", entity.id, entity, targetClinicId)
    suspend fun pushPatientAllergy(entity: PatientAllergyEntity, targetClinicId: String? = null) = pushToCloud("patient_allergies", entity.id, entity, targetClinicId)
    suspend fun pushPatientAllergyHistory(entity: PatientAllergyHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_allergy_history", entity.id, entity, targetClinicId)

    fun getCurrentUserUid(): String = authManager.currentUid ?: ""

    suspend fun pushToCloud(collection: String, id: String, data: Any, targetClinicId: String? = null, isDelete: Boolean = false) {
        quiescenceMutex.withLock {
            if (isRestoreQuiesced.get()) {
                Log.e("SyncManager", "pushToCloud BLOCKED: Restore quiescence is active")
                throw IllegalStateException("SYNC_QUIESCED: Cannot execute pushToCloud while restore quiescence is active.")
            }
            activePushCount.incrementAndGet()
        }

        try {
            val session = sessionManager.session.value
            if (!session.isAuthorized) {
                Log.e("SyncManager", "pushToCloud BLOCKED: No authorized canonical session for $collection/$id")
                throw IllegalStateException("SECURITY_VIOLATION: No active authorized ClinicSession found for pushToCloud operation.")
            }

            val clinicId = targetClinicId ?: session.activeClinicId
            
            if (clinicId != session.activeClinicId) {
                Log.e("SyncManager", "pushToCloud BLOCKED: Attempted to push to unauthorized clinicId='$clinicId' (Session is for '${session.activeClinicId}')")
                throw IllegalStateException("SECURITY_VIOLATION: Attempted to push data to unauthorized clinicId '$clinicId'")
            }

            Log.d("AO_FORENSIC_B1_CLOUD", "SyncManager.pushToCloud collection=$collection id=$id clinicId=$clinicId isDelete=$isDelete timestamp=${System.currentTimeMillis()}")

            if (isDelete) {
                db.collection("clinics").document(clinicId).collection(collection)
                    .document(id).delete().await()
            } else {
                db.collection("clinics").document(clinicId).collection(collection)
                    .document(id).set(data, SetOptions.merge()).await()
            }
            if (isOnline) updateStatus(SyncStatus.SYNCED)
        } catch (e: Exception) {
            Log.e("AO_FORENSIC_B1_CLOUD", "SyncManager.pushToCloud EXCEPTION collection=$collection id=$id: ${e.javaClass.simpleName} - ${e.message}", e)
            if (isOnline) updateStatus(SyncStatus.FIREBASE_ERROR)
            throw e
        } finally {
            activePushCount.decrementAndGet()
        }
    }

    suspend fun recordPendingPush(collection: String, id: String, clinicId: String, isDelete: Boolean = false) {
        try {
            val pending = PendingPushEntity(
                id = id,
                collection = collection,
                documentId = id,
                clinicId = clinicId,
                dataJson = "",
                createdAt = System.currentTimeMillis(),
                isDelete = isDelete
            )
            dbInstance.pendingPushDao().insert(pending)
        } catch (e: Exception) {
            Log.e("SyncManager", "Failed to record transactional pending push: ${e.message}")
        }
    }

    suspend fun deletePatient(id: String, targetClinicId: String? = null) = deleteFromCloud("patients", id, targetClinicId)
    suspend fun deleteAppointment(id: String, targetClinicId: String? = null) = deleteFromCloud("appointments", id, targetClinicId)
    suspend fun deleteVisit(id: String, targetClinicId: String? = null) = deleteFromCloud("visits", id, targetClinicId)
    suspend fun deleteToothRecord(id: String, targetClinicId: String? = null) = deleteFromCloud("tooth_records", id, targetClinicId)
    suspend fun deleteLabOrder(id: String, targetClinicId: String? = null) = deleteFromCloud("lab_orders", id, targetClinicId)
    suspend fun deleteExpense(id: String, targetClinicId: String? = null) = deleteFromCloud("expenses", id, targetClinicId)
    suspend fun deleteMemo(id: String, targetClinicId: String? = null) = deleteFromCloud("memos", id, targetClinicId)
    suspend fun deletePrice(id: String, targetClinicId: String? = null) = deleteFromCloud("price_list", id, targetClinicId)
    suspend fun deleteLedgerEntry(id: String, targetClinicId: String? = null) = deleteFromCloud("ledger_entries", id, targetClinicId)
    suspend fun deleteMedicalReport(id: String, targetClinicId: String? = null) = deleteFromCloud("medical_reports", id, targetClinicId)
    suspend fun deleteMedia(id: String, targetClinicId: String? = null) = deleteFromCloud("media", id, targetClinicId)

    private suspend fun deleteFromCloud(collection: String, id: String, targetClinicId: String? = null) {
        pushToCloud(collection, id, Any(), targetClinicId, isDelete = true)
    }
}
