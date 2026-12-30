package com.aoclinic.system

import com.aoclinic.BuildConfig
import com.aoclinic.data.db.*
import com.aoclinic.data.sync.SyncTables
import com.aoclinic.data.sync.SyncUiState
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.ExpenseRepository
import com.aoclinic.data.repo.MaintenanceRepository
import com.aoclinic.data.repo.MemoRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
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

@OptIn(FlowPreview::class)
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
    private var currentRole: UserRole? = null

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

    private val _deniedCollections = MutableStateFlow<Set<String>>(emptySet())
    val deniedCollections: StateFlow<Set<String>> = _deniedCollections.asStateFlow()
    
    val isSynced = _syncStatus.map { it == SyncStatus.SYNCED }
        .stateIn(applicationScope, SharingStarted.Eagerly, true)

    val uiState: Flow<SyncUiState> = combine(
        syncStatus,
        pendingPushDao.countPendingFlow(),
        pendingPushDao.countReviewableFlow()
    ) { s, pendingCount, reviewableCount ->
        SyncUiState(s, pendingCount, reviewableCount)
    }

    private var isOnline = true

    init {
    }

    fun startRealtimeSync() {
        // 1. Sync work trigger based on canonical session readiness
        applicationScope.launch {
            sessionManager.session.collect { session ->
                val newClinicId = if (session.isAuthorized) session.activeClinicId else null
                val newUid = if (session.isAuthorized) session.uid else null
                val newRole = if (session.isAuthorized) session.role else null

                val sessionChanged = newClinicId != null &&
                        newUid != null &&
                        (newClinicId != currentActiveClinicId || newUid != currentActiveUid || newRole != currentRole)
                
                if (sessionChanged) {
                    Log.i("SyncManager", "Canonical Session READY: Starting sync & recovery for uid='$newUid' clinicId='$newClinicId'")
                    
                    if (newUid.isNotBlank()) {
                        pendingPushDao.requeueBlockedForSession(newUid, newClinicId)
                    }

                    if (currentActiveClinicId != null && newClinicId != null && newClinicId != currentActiveClinicId) {
                        Log.d("SyncManager", "Teardown old clinic data for clinicId='$currentActiveClinicId'")
                        try {
                            maintenanceRepository.clearLocalData()
                        } catch (e: Exception) {
                            Log.e("SyncManager", "Failed to clear local data: ${e.message}", e)
                        }
                    }
                    
                    currentActiveClinicId = newClinicId
                    currentActiveUid = newUid
                    currentRole = newRole
                    setupClinicListeners(newClinicId, session.role)
                    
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

        // 3. Outbox pending push kick trigger
        applicationScope.launch {
            pendingPushDao.countPendingFlow()
                .debounce(300L)
                .distinctUntilChanged()
                .collect { count ->
                    if (count > 0 && isOnline && !currentActiveClinicId.isNullOrBlank() && !isRestoreQuiesced.get()) {
                        Log.i("SyncManager", "Pending push count is $count (> 0). Kicking SyncWorker.")
                        SyncWorker.kick(context)
                    }
                }
        }

        // 4. Foreground ticker
        applicationScope.launch {
            var tickerJob: Job? = null
            pendingPushDao.countPendingFlow()
                .distinctUntilChanged()
                .collect { count ->
                    val shouldTick = count > 0 && isOnline && sessionManager.session.value.isAuthorized && !isRestoreQuiesced.get()
                    if (shouldTick && tickerJob == null) {
                        tickerJob = launch {
                            while (true) {
                                val currentCount = try { pendingPushDao.countPendingFlow().first() } catch (e: Exception) { 0 }
                                val activeSession = sessionManager.session.value
                                if (currentCount > 0 && isOnline && activeSession.isAuthorized && !isRestoreQuiesced.get()) {
                                    Log.i("SyncManager", "Foreground ticker: kicking SyncWorker (pending=$currentCount)")
                                    SyncWorker.kick(context)
                                    delay(60_000L)
                                } else {
                                    break
                                }
                            }
                            tickerJob = null
                        }
                    } else if (!shouldTick) {
                        tickerJob?.cancel()
                        tickerJob = null
                    }
                }
        }
    }

    fun onAppForeground() {
        applicationScope.launch {
            try {
                val pendingCount = pendingPushDao.countPendingFlow().first()
                val session = sessionManager.session.value
                if (pendingCount > 0 && isOnline && session.isAuthorized && !isRestoreQuiesced.get()) {
                    Log.i("SyncManager", "App foreground: pending count is $pendingCount (> 0). Enqueuing SyncWorker (REPLACE).")
                    SyncWorker.enqueue(context)
                }
            } catch (e: Exception) {
                Log.e("SyncManager", "Failed to check pending count on app foreground", e)
            }
        }
    }

    private fun updateStatus(newStatus: SyncStatus) {
        _syncStatus.value = newStatus
    }

    private fun teardownClinicSync() {
        activeListeners.forEach { it.remove() }
        activeListeners.clear()
        currentActiveClinicId = null
        currentActiveUid = null
        currentRole = null
        _deniedCollections.value = emptySet()
        Log.d("SyncManager", "Clinic listeners removed")
    }

    private val syncHandlers: Map<String, suspend (DocumentSnapshot, String, String) -> Unit> = mapOf(
        "patients" to ::applyRemotePatients,
        "appointments" to ::applyRemoteAppointments,
        "visits" to ::applyRemoteVisits,
        "tooth_records" to ::applyRemoteToothRecords,
        "ledger_entries" to ::applyRemoteLedgerEntries,
        "lab_orders" to ::applyRemoteLabOrders,
        "expenses" to ::applyRemoteExpenses,
        "memos" to ::applyRemoteMemos,
        "price_list" to ::applyRemotePriceList,
        "medical_reports" to ::applyRemoteMedicalReports,
        "media" to ::applyRemoteMedia,
        "treatment_cases" to ::applyRemoteTreatmentCases,
        "treatment_recommendations" to ::applyRemoteTreatmentRecommendations,
        "lab_order_history" to ::applyRemoteLabOrderHistory,
        "lab_order_visits" to ::applyRemoteLabOrderVisits,
        "clinical_facts" to ::applyRemoteClinicalFacts,
        "canonical_clinical_findings" to ::applyRemoteCanonicalClinicalFindings,
        "canonical_tooth_states" to ::applyRemoteCanonicalToothStates,
        "canonical_clinical_procedures" to ::applyRemoteCanonicalClinicalProcedures,
        "patient_allergies" to ::applyRemotePatientAllergies,
        "patient_allergy_history" to ::applyRemotePatientAllergyHistory,
        "patient_medications" to ::applyRemotePatientMedications,
        "patient_medication_history" to ::applyRemotePatientMedicationHistory,
        "patient_conditions" to ::applyRemotePatientConditions,
        "patient_condition_history" to ::applyRemotePatientConditionHistory,
        "patient_risks" to ::applyRemotePatientRisks,
        "patient_risk_history" to ::applyRemotePatientRiskHistory,
        "patient_surgical_history" to ::applyRemotePatientSurgicalHistory,
        "patient_surgical_history_history" to ::applyRemotePatientSurgicalHistoryHistory,
        "tooth_diagnoses" to ::applyRemoteToothDiagnoses,
        "clinic_diagnosis_catalog" to ::applyRemoteClinicDiagnosisCatalog,
        "diagnosis_procedure_links" to ::applyRemoteDiagnosisProcedureLinks,
        "clinical_procedures" to ::applyRemoteClinicalProcedures,
        "treatment_sessions" to ::applyRemoteTreatmentSessions,
        "canals" to ::applyRemoteCanals,
        "audit_logs" to ::applyRemoteAuditLogs,
        "labs" to ::applyRemoteLabs
    )

    private fun setupClinicListeners(clinicId: String, role: UserRole) {
        if (isRestoreQuiesced.get()) return
        teardownClinicSync()
        
        Log.i("SyncManager", "Registering listeners for clinicId='$clinicId'")

        val collections = SyncTables.collectionsFor(role)
        Log.i("SyncManager", "Listening to ${collections.size} of 33 collections for role $role")

        collections.forEach { collectionName ->
            val listener = db.collection("clinics").document(clinicId).collection(collectionName)
                .addSnapshotListener { snapshots, e ->
                    if (e != null) {
                        val isPermissionDenied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                                                 e.message?.contains("PERMISSION_DENIED") == true ||
                                                 e.message?.contains("permission-denied") == true
                        if (isPermissionDenied) {
                            Log.w("SyncManager", "Permission denied for $collectionName: ${e.message}")
                            _deniedCollections.value = _deniedCollections.value + collectionName
                            return@addSnapshotListener
                        }
                        Log.e("SyncManager", "Listener failed for $collectionName: ${e.message}", e)
                        if (isOnline) updateStatus(SyncStatus.FIREBASE_ERROR)
                        return@addSnapshotListener
                    }
                    
                    _deniedCollections.value = _deniedCollections.value - collectionName
                    updateStatus(SyncStatus.SYNCED)

                    snapshots?.let { docs ->
                        applicationScope.launch {
                            docs.documentChanges.forEach { change ->
                                try {
                                    val doc = change.document
                                    val docId = doc.id

                                    if (change.type == DocumentChange.Type.REMOVED) {
                                        if (SyncTables.appliesRemoval(collectionName)) {
                                            Log.i("SyncManager", "Hard removal received for $collectionName/$docId. Deleting locally.")
                                            when (collectionName) {
                                                "appointments" -> appointmentRepository.deleteAppointmentLocallyOnly(docId)
                                                "expenses" -> expenseRepository.deleteExpenseLocallyOnly(docId)
                                                "memos" -> memoRepository.deleteMemoLocallyOnly(docId)
                                                "lab_orders" -> labOrderRepository.deleteLabOrderLocallyOnly(docId)
                                                "tooth_diagnoses" -> {
                                                    applicationScope.launch {
                                                        val local = dbInstance.toothDiagnosisDao().getByIdOnce(docId)
                                                        if (local != null) {
                                                            dbInstance.toothDiagnosisDao().upsert(local.copy(isDeleted = true, updatedAt = System.currentTimeMillis()))
                                                        }
                                                    }
                                                }
                                            }
                                        } else {
                                            Log.d("SyncManager", "Ignoring REMOVED change for $collectionName/$docId")
                                        }
                                        return@forEach
                                    }

                                    if (change.document.metadata.hasPendingWrites()) {
                                        return@forEach
                                    }

                                    val handler = syncHandlers[collectionName]
                                    if (handler == null) {
                                        Log.w("SyncManager", "No sync handler for collection=$collectionName doc=$docId")
                                        return@forEach
                                    }
                                    handler(doc, docId, clinicId)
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

    internal suspend fun applyRemotePatients(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.patientDao().getAnyByIdOnce(clinicId, docId)
        if (local != null) {
            val contentDiffers = local.name != remote.name ||
                                 local.phone != remote.phone ||
                                 local.age != remote.age ||
                                 local.gender != remote.gender ||
                                 local.address != remote.address ||
                                 local.medicalHistory != remote.medicalHistory ||
                                 local.chronicMeds != remote.chronicMeds ||
                                 local.surgicalHistory != remote.surgicalHistory ||
                                 local.forbiddenDrugs != remote.forbiddenDrugs ||
                                 local.hasHeartDisease != remote.hasHeartDisease ||
                                 local.hasAllergy != remote.hasAllergy ||
                                 local.isOnBloodThinners != remote.isOnBloodThinners ||
                                 local.hasDiabetes != remote.hasDiabetes ||
                                 local.hasHepatitis != remote.hasHepatitis ||
                                 local.hasPregnancy != remote.hasPregnancy ||
                                 local.otherChronicConditions != remote.otherChronicConditions ||
                                 local.tags != remote.tags ||
                                 local.assignedDoctorId != remote.assignedDoctorId ||
                                 local.isTransferred != remote.isTransferred ||
                                 local.familyId != remote.familyId ||
                                 local.familyRole != remote.familyRole ||
                                 local.hasActiveCase != remote.hasActiveCase ||
                                 local.isDeleted != remote.isDeleted

            val hasPendingOutbox = pendingPushDao.getPendingPush("patients", docId) != null

            if (contentDiffers && (remote.version == local.version || hasPendingOutbox)) {
                val existingConflict = dbInstance.syncConflictDao().getUnresolvedByDocAndVersions(
                    clinicId = clinicId,
                    docId = docId,
                    localVersion = local.version,
                    remoteVersion = remote.version
                )
                if (existingConflict == null) {
                    val conflict = SyncConflictEntity(
                        id = IdGenerator.generate("CONF_"),
                        clinicId = clinicId,
                        collection = "patients",
                        docId = docId,
                        localJson = json.encodeToString(local),
                        remoteJson = json.encodeToString(remote),
                        localVersion = local.version,
                        remoteVersion = remote.version,
                        localUpdatedAt = local.updatedAt,
                        remoteUpdatedAt = remote.updatedAt,
                        createdAt = System.currentTimeMillis()
                    )
                    dbInstance.syncConflictDao().insert(conflict)
                }
            }
        }

        val shouldApply = SyncTables.shouldApplyRemote(local?.version, local?.updatedAt ?: 0L, remote.version, remote.updatedAt) &&
            !(local?.isDeleted == true && !remote.isDeleted && local.version > remote.version)

        if (shouldApply) {
            dbInstance.patientDao().upsert(remote)
        }
    }

    internal suspend fun applyRemoteAppointments(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(AppointmentEntity::class.java)!!.copy(id = docId).withEffectiveDuration()
        val local = dbInstance.appointmentDao().getByIdOnce(clinicId, docId)?.withEffectiveDuration()
        if (local != null) {
            val contentDiffers = local.date != remote.date ||
                                 local.notes != remote.notes ||
                                 local.nextStep != remote.nextStep ||
                                 local.contactStatus != remote.contactStatus ||
                                 local.isCompleted != remote.isCompleted ||
                                 local.isDeleted != remote.isDeleted ||
                                 local.durationMinutes != remote.durationMinutes ||
                                 local.procedureId != remote.procedureId ||
                                 local.cancelReason != remote.cancelReason

            val hasPendingOutbox = pendingPushDao.getPendingPush("appointments", docId) != null

            if (contentDiffers && (remote.version == local.version || hasPendingOutbox)) {
                val existingConflict = dbInstance.syncConflictDao().getUnresolvedByDocAndVersions(
                    clinicId = clinicId,
                    docId = docId,
                    localVersion = local.version,
                    remoteVersion = remote.version
                )
                if (existingConflict == null) {
                    val conflict = SyncConflictEntity(
                        id = IdGenerator.generate("CONF_"),
                        clinicId = clinicId,
                        collection = "appointments",
                        docId = docId,
                        localJson = json.encodeToString(local),
                        remoteJson = json.encodeToString(remote),
                        localVersion = local.version,
                        remoteVersion = remote.version,
                        localUpdatedAt = local.updatedAt,
                        remoteUpdatedAt = remote.updatedAt,
                        createdAt = System.currentTimeMillis()
                    )
                    dbInstance.syncConflictDao().insert(conflict)
                }
            }
        }

        if (SyncTables.shouldApplyRemote(local?.version, local?.updatedAt ?: 0L, remote.version, remote.updatedAt)) {
            dbInstance.appointmentDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteVisits(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(VisitEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.visitDao().getByIdOnce(docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.visitDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteToothRecords(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = parseToothRecord(doc, docId, clinicId)
        val local = dbInstance.toothRecordDao().getByIdOnce(docId)
        // Rule: Do not accept a remote document as newer on version alone when it carries no details and the local row has some.
        val acceptRemote = when {
            local == null -> true
            remote.version > local.version -> {
                val remoteHasDetails = remote.detailsJson.isNotBlank() && remote.detailsJson != "{}"
                val localHasDetails = local.detailsJson.isNotBlank() && local.detailsJson != "{}"
                if (!remoteHasDetails && localHasDetails) {
                    false
                } else {
                    true
                }
            }
            remote.version == local.version -> true
            else -> false
        }
        if (acceptRemote) {
            dbInstance.toothRecordDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteLedgerEntries(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(LedgerEntry::class.java)!!.copy(id = docId)
        val normalized = remote.copy(
            amountPiastres = Piastres.resolve(remote.amount, remote.amountPiastres),
            labFeePiastres = Piastres.resolve(remote.labFee, remote.labFeePiastres)
        )
        val local = dbInstance.ledgerDao().getById(docId)
        if (local == null || normalized.version >= local.version) {
            dbInstance.ledgerDao().upsert(normalized)
        }
    }

    private suspend fun applyRemoteLabOrders(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(LabOrderEntity::class.java)!!.copy(id = docId)
        val rawStatus = remote.status?.uppercase()?.trim()
        val normalizedStatus = if (rawStatus.isNullOrBlank() || rawStatus == "CREATED") {
            "DRAFT"
        } else {
            when (rawStatus) {
                "SENT" -> "SENT"
                "RECEIVED" -> "RECEIVED"
                "ACCEPTED" -> "RECEIVED"
                "REMAKE_REQUIRED" -> "RETURNED_TO_LAB"
                "RETURNED_TO_LAB" -> "RETURNED_TO_LAB"
                "DELIVERED" -> "DELIVERED"
                "DRAFT" -> "DRAFT"
                else -> "DRAFT"
            }
        }
        val normalized = remote.copy(
            status = normalizedStatus,
            costPiastres = if (remote.costPiastres == null && remote.cost != null) Piastres.fromPounds(remote.cost) else remote.costPiastres
        )
        val local = dbInstance.labOrderDao().getByIdOnce(docId)
        if (local == null || normalized.version >= local.version) {
            dbInstance.labOrderDao().upsert(normalized)
        }
    }

    suspend fun applyRemoteLabs(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(LabEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.labDao().getByIdOnce(docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.labDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteExpenses(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(ExpenseEntity::class.java)!!.copy(id = docId)
        val normalized = remote.copy(
            amountPiastres = Piastres.resolve(remote.amount, remote.amountPiastres)
        )
        val local = dbInstance.expenseDao().getAnyByIdOnce(clinicId, docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.expenseDao().upsert(normalized)
        }
    }

    private suspend fun applyRemoteMemos(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(MemoEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.memoDao().getByIdOnce(docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.memoDao().upsert(remote)
        }
    }

    private suspend fun applyRemotePriceList(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PriceListEntity::class.java)!!.copy(id = docId)
        val normalized = remote.copy(
            pricePiastres = Piastres.resolve(remote.price, remote.pricePiastres)
        )
        val local = dbInstance.priceListDao().getByIdOnce(docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.priceListDao().upsert(normalized)
        }
    }

    private suspend fun applyRemoteMedicalReports(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(MedicalReportEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.medicalReportDao().getByIdOnce(clinicId, docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.medicalReportDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteMedia(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(MediaEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemoteTreatmentCases(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(TreatmentCaseEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.treatmentCaseDao().getByIdOnce(clinicId, docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.treatmentCaseDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteTreatmentRecommendations(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(TreatmentRecommendationEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.treatmentRecommendationDao().getByIdOnce(clinicId, docId)
        if (local == null || remote.version >= local.version) {
            dbInstance.treatmentRecommendationDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteLabOrderHistory(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(LabOrderHistoryEntity::class.java)!!.copy(id = docId)
        val local = dbInstance.labOrderHistoryDao().getByIdOnce(docId)
        if (local == null) {
            dbInstance.labOrderHistoryDao().insert(remote)
        }
    }

    private suspend fun applyRemoteLabOrderVisits(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(LabOrderVisitEntity::class.java)!!
        dbInstance.labOrderVisitDao().linkVisit(remote)
    }

    private suspend fun applyRemoteClinicalFacts(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(ClinicalFactEntity::class.java)!!.copy(id = docId)
        if (remote.id.isBlank() || remote.clinicId.isBlank() || remote.patientId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid clinical_facts document: id=${remote.id}, clinicId=${remote.clinicId}, patientId=${remote.patientId}")
            return
        }
        val local = dbInstance.clinicalFactDao().getFactByIdOnce(clinicId, docId)
        if (PullPolicy.applyFact(local?.version, remote.version)) {
            dbInstance.clinicalFactDao().upsertFact(remote)
        }
    }

    private suspend fun applyRemoteCanonicalClinicalFindings(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(CanonicalClinicalFindingEntity::class.java)!!.copy(id = docId)
        if (remote.id.isBlank() || remote.clinicId.isBlank() || remote.patientId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid canonical_clinical_findings document: id=${remote.id}, clinicId=${remote.clinicId}, patientId=${remote.patientId}")
            return
        }
        val local = dbInstance.canonicalProcedureDao().getFindingByIdOnce(clinicId, docId)
        if (local == null) {
            dbInstance.canonicalProcedureDao().upsertFinding(remote)
        }
    }

    internal suspend fun applyRemoteCanonicalClinicalProcedures(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(CanonicalClinicalProcedureEntity::class.java)!!.copy(id = docId)
        if (remote.id.isBlank() || remote.clinicId.isBlank() || remote.patientId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid canonical_clinical_procedures document: id=${remote.id}, clinicId=${remote.clinicId}, patientId=${remote.patientId}")
            return
        }
        val local = dbInstance.canonicalProcedureDao().getProcedureByIdOnce(clinicId, docId)
        val contentDiffers = local != null && json.encodeToString(local) != json.encodeToString(remote)
        val hasPendingLocalPush = dbInstance.pendingPushDao().getPendingPush("canonical_clinical_procedures", docId) != null
        when (PullPolicy.canonicalProcedureDecision(local?.updatedAt, remote.updatedAt, contentDiffers, hasPendingLocalPush)) {
            PullDecision.APPLY -> dbInstance.canonicalProcedureDao().upsertProcedure(remote)
            PullDecision.SKIP -> Unit
            PullDecision.CONFLICT -> insertCanonicalProcedureConflict(local, remote, clinicId, docId)
        }
    }

    private suspend fun insertCanonicalProcedureConflict(
        local: CanonicalClinicalProcedureEntity?,
        remote: CanonicalClinicalProcedureEntity,
        clinicId: String,
        docId: String
    ) {
        if (local != null) {
            val existingConflict = dbInstance.syncConflictDao().getUnresolvedByDocAndVersions(
                clinicId = clinicId,
                docId = docId,
                localVersion = 0L,
                remoteVersion = 0L
            )
            if (existingConflict == null) {
                val conflict = SyncConflictEntity(
                    id = IdGenerator.generate("CONF_"),
                    clinicId = clinicId,
                    collection = "canonical_clinical_procedures",
                    docId = docId,
                    localJson = json.encodeToString(local),
                    remoteJson = json.encodeToString(remote),
                    localVersion = 0L,
                    remoteVersion = 0L,
                    localUpdatedAt = local.updatedAt,
                    remoteUpdatedAt = remote.updatedAt,
                    createdAt = System.currentTimeMillis()
                )
                dbInstance.syncConflictDao().insert(conflict)
            }
        }
    }

    private suspend fun applyRemoteCanonicalToothStates(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(CanonicalToothStateEntity::class.java)!!.copy(id = docId)
        if (remote.id.isBlank() || remote.clinicId.isBlank() || remote.patientId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid canonical_tooth_states document: id=${remote.id}, clinicId=${remote.clinicId}, patientId=${remote.patientId}")
            return
        }
        val local = dbInstance.canonicalProcedureDao().getToothStateByIdOnce(clinicId, docId)
        if (PullPolicy.applyToothState(local?.updatedAt, remote.updatedAt)) {
            dbInstance.canonicalProcedureDao().upsertToothState(remote)
        }
    }



    private suspend fun applyRemotePatientAllergies(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientAllergyEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemotePatientAllergyHistory(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientAllergyHistoryEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemotePatientMedications(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientMedicationEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemotePatientMedicationHistory(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientMedicationHistoryEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemotePatientConditions(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientConditionEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemotePatientConditionHistory(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientConditionHistoryEntity::class.java)!!.copy(id = docId)
        val historyList = dbInstance.patientConditionDao().historyForConditionOnce(clinicId, remote.conditionId)
        val existing = historyList.find { it.id == docId }
        if (existing == null) {
            dbInstance.patientConditionDao().upsertHistory(remote)
        }
    }

    private suspend fun applyRemotePatientRisks(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientRiskEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemotePatientRiskHistory(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientRiskHistoryEntity::class.java)!!.copy(id = docId)
        val historyList = dbInstance.patientRiskDao().historyForRiskOnce(clinicId, remote.riskId)
        val existing = historyList.find { it.id == docId }
        if (existing == null) {
            dbInstance.patientRiskDao().upsertHistory(remote)
        }
    }

    private suspend fun applyRemotePatientSurgicalHistory(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientSurgicalHistoryEntity::class.java)!!.copy(id = docId)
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

    private suspend fun applyRemotePatientSurgicalHistoryHistory(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(PatientSurgicalHistoryHistoryEntity::class.java)!!.copy(id = docId)
        val historyList = dbInstance.patientSurgicalHistoryDao().historyForSurgicalHistoryOnce(clinicId, remote.surgicalHistoryId)
        val existing = historyList.find { it.id == docId }
        if (existing == null) {
            dbInstance.patientSurgicalHistoryDao().upsertHistory(remote)
        }
    }

    private suspend fun parseToothRecord(doc: DocumentSnapshot, docId: String, clinicId: String): ToothRecordEntity {
        val visitId = doc.getString("visitId") ?: ""
        val caseId = doc.getString("caseId")
        val objectiveId = doc.getString("objectiveId")
        val groupId = doc.getString("groupId")
        val toothNumber = doc.getLong("toothNumber")?.toInt() ?: 0
        val procTypeStr = doc.getString("procedureType") ?: "FILLING"
        val procType = try { ProcedureType.valueOf(procTypeStr) } catch (_: Exception) { ProcedureType.FILLING }
        val statusStr = doc.getString("status") ?: "ACTIVE"
        val status = try { RecordStatus.valueOf(statusStr) } catch (_: Exception) { RecordStatus.ACTIVE }
        val local = dbInstance.toothRecordDao().getByIdOnce(docId)
        val rawDetails = doc.getString("detailsJson")
        val detailsJson = if (rawDetails.isNullOrBlank() || rawDetails == "{}") {
            local?.detailsJson?.takeIf { !it.isBlank() && it != "{}" } ?: "{}"
        } else {
            rawDetails
        }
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
    suspend fun pushAuditLog(entity: AuditLogEntity, targetClinicId: String? = null) = pushToCloud("audit_logs", entity.id, stampAuditClinicId(entity, targetClinicId ?: sessionManager.session.value.activeClinicId), targetClinicId)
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
    suspend fun pushCanonicalClinicalProcedure(entity: CanonicalClinicalProcedureEntity, targetClinicId: String? = null) = pushToCloud("canonical_clinical_procedures", entity.id, entity, targetClinicId)
    suspend fun pushPatientMedication(entity: PatientMedicationEntity, targetClinicId: String? = null) = pushToCloud("patient_medications", entity.id, entity, targetClinicId)
    suspend fun pushPatientMedicationHistory(entity: PatientMedicationHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_medication_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientCondition(entity: PatientConditionEntity, targetClinicId: String? = null) = pushToCloud("patient_conditions", entity.id, entity, targetClinicId)
    suspend fun pushPatientConditionHistory(entity: PatientConditionHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_condition_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientRisk(entity: PatientRiskEntity, targetClinicId: String? = null) = pushToCloud("patient_risks", entity.id, entity, targetClinicId)
    suspend fun pushPatientRiskHistory(entity: PatientRiskHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_risk_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientSurgicalHistory(entity: PatientSurgicalHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_surgical_history", entity.id, entity, targetClinicId)
    suspend fun pushPatientSurgicalHistoryHistory(entity: PatientSurgicalHistoryHistoryEntity, targetClinicId: String? = null) = pushToCloud("patient_surgical_history_history", entity.id, entity, targetClinicId)
    suspend fun pushToothDiagnosis(entity: ToothDiagnosisEntity, targetClinicId: String? = null) = pushToCloud("tooth_diagnoses", entity.id, entity, targetClinicId)
    suspend fun pushClinicDiagnosisCatalog(entity: ClinicDiagnosisCatalogEntity, targetClinicId: String? = null) = pushToCloud("clinic_diagnosis_catalog", entity.id, entity, targetClinicId)
    suspend fun pushDiagnosisProcedureLink(entity: DiagnosisProcedureLinkEntity, targetClinicId: String? = null) = pushToCloud("diagnosis_procedure_links", entity.id, entity, targetClinicId)
    suspend fun pushClinicalProcedure(entity: ClinicalProcedureEntity, targetClinicId: String? = null) = pushToCloud("clinical_procedures", entity.id, entity, targetClinicId)
    suspend fun pushTreatmentSession(entity: TreatmentSessionEntity, targetClinicId: String? = null) = pushToCloud("treatment_sessions", entity.id, entity, targetClinicId)
    suspend fun pushCanal(entity: CanalEntity, targetClinicId: String? = null) = pushToCloud("canals", entity.id, entity, targetClinicId)

    private suspend fun applyRemoteToothDiagnoses(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(ToothDiagnosisEntity::class.java)!!.copy(id = docId, clinicId = clinicId)
        if (remote.id.isBlank() || remote.clinicId.isBlank() || remote.patientId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid tooth_diagnoses document: id=${remote.id}, clinicId=${remote.clinicId}, patientId=${remote.patientId}")
            return
        }
        val local = dbInstance.toothDiagnosisDao().getByIdOnce(docId)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            dbInstance.toothDiagnosisDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteClinicDiagnosisCatalog(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(ClinicDiagnosisCatalogEntity::class.java)!!.copy(id = docId, clinicId = clinicId)
        if (remote.id.isBlank() || remote.clinicId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid clinic_diagnosis_catalog document: id=${remote.id}, clinicId=${remote.clinicId}")
            return
        }
        val local = dbInstance.clinicDiagnosisCatalogDao().getByIdOnce(docId)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            dbInstance.clinicDiagnosisCatalogDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteDiagnosisProcedureLinks(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(DiagnosisProcedureLinkEntity::class.java)!!.copy(id = docId, clinicId = clinicId)
        if (remote.id.isBlank() || remote.clinicId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid diagnosis_procedure_links document: id=${remote.id}, clinicId=${remote.clinicId}")
            return
        }
        val local = dbInstance.diagnosisProcedureLinkDao().getByIdOnce(docId)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            dbInstance.diagnosisProcedureLinkDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteClinicalProcedures(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(ClinicalProcedureEntity::class.java)!!.copy(id = docId)
        if (remote.id.isBlank() || clinicId.isBlank() || remote.visitId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid clinical_procedures document: id=${remote.id}, clinicId=$clinicId, visitId=${remote.visitId}")
            return
        }
        val local = dbInstance.clinicalProcedureDao().getByIdOnce(docId)
        if (local == null || remote.updatedAt >= local.updatedAt) {
            dbInstance.clinicalProcedureDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteTreatmentSessions(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(TreatmentSessionEntity::class.java)!!.copy(id = docId)
        if (remote.id.isBlank() || clinicId.isBlank() || remote.procedureId.isBlank() || remote.visitId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid treatment_sessions document: id=${remote.id}, clinicId=$clinicId, procedureId=${remote.procedureId}")
            return
        }
        val local = dbInstance.treatmentSessionDao().getByIdOnce(docId)
        if (local == null || remote.timestamp >= local.timestamp) {
            dbInstance.treatmentSessionDao().upsert(remote)
        }
    }

    internal suspend fun applyRemoteCanals(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(CanalEntity::class.java)!!.copy(id = docId)
        if (remote.id.isBlank() || clinicId.isBlank() || remote.sessionId.isBlank()) {
            Log.w("SyncManager", "Skipping invalid canals document: id=${remote.id}, clinicId=$clinicId, sessionId=${remote.sessionId}")
            return
        }
        val local = dbInstance.canalDao().getByIdOnce(docId)
        if (local == null || remote.timestamp >= local.timestamp) {
            dbInstance.canalDao().upsert(remote)
        }
    }

    private suspend fun applyRemoteAuditLogs(doc: DocumentSnapshot, docId: String, clinicId: String) {
        val remote = doc.toObject(AuditLogEntity::class.java)!!.copy(id = docId, clinicId = clinicId)
        val local = dbInstance.auditLogDao().getByIdOnce(clinicId, docId)
        if (local == null) {
            dbInstance.auditLogDao().insert(remote)
        }
    }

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

            Log.d("AO_FORENSIC_B1_CLOUD", "SyncManager.pushToCloud collection=$collection isDelete=$isDelete timestamp=${System.currentTimeMillis()}")

            if (isDelete) {
                withTimeout(20_000L) {
                    db.collection("clinics").document(clinicId).collection(collection)
                        .document(id).delete().await()
                }
            } else {
                withTimeout(20_000L) {
                    db.collection("clinics").document(clinicId).collection(collection)
                        .document(id).set(data, SetOptions.merge()).await()
                }
            }
            context.getSharedPreferences("ao_clinic_sync_meta", Context.MODE_PRIVATE)
                .edit()
                .putLong("last_push_$collection", System.currentTimeMillis())
                .apply()
            if (isOnline) updateStatus(SyncStatus.SYNCED)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            Log.e("AO_FORENSIC_B1_CLOUD", "SyncManager.pushToCloud TIMEOUT collection=$collection", e)
            if (isOnline) updateStatus(SyncStatus.FIREBASE_ERROR)
            throw java.io.IOException("push timeout", e)
        } catch (e: Exception) {
            Log.e("AO_FORENSIC_B1_CLOUD", "SyncManager.pushToCloud EXCEPTION collection=$collection: ${e.javaClass.simpleName} - ${e.message}", e)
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

internal fun stampAuditClinicId(entity: AuditLogEntity, clinicId: String): AuditLogEntity =
    if (entity.clinicId.isBlank()) entity.copy(clinicId = clinicId) else entity
