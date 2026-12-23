package com.aoclinic.system

import android.content.Context
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.aoclinic.data.repo.AppointmentRepository
import com.aoclinic.system.NotificationHelper
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.concurrent.TimeUnit
import android.util.Log
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.ClinicalMediaRepository
import com.aoclinic.data.repo.ClinicalRepository
import com.aoclinic.data.repo.ExpenseRepository
import com.aoclinic.data.repo.LabOrderRepository
import com.aoclinic.data.repo.MemoRepository
import com.aoclinic.data.repo.PatientRepository
import com.aoclinic.data.repo.PriceListRepository
import com.aoclinic.data.repo.ToothRecordRepository
import com.aoclinic.data.repo.TreatmentCaseRepository
import com.aoclinic.data.repo.TreatmentPlanRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestoreException

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val patientRepository: PatientRepository,
    private val clinicalRepository: ClinicalRepository,
    private val toothRecordRepo: ToothRecordRepository,
    private val treatmentCaseRepo: TreatmentCaseRepository,
    private val treatmentPlanRepo: TreatmentPlanRepository,
    private val mediaRepo: ClinicalMediaRepository,
    private val labOrderRepository: LabOrderRepository,
    private val appointmentRepository: AppointmentRepository,
    private val expenseRepository: ExpenseRepository,
    private val memoRepository: MemoRepository,
    private val priceListRepository: PriceListRepository,
    private val pendingPushDao: PendingPushDao,
    private val syncManager: SyncManager,
    private val sessionManager: SessionManager,
    private val dbInstance: AppDatabase
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (syncManager.isQuiesced()) {
            Log.w("SyncWorker", "Sync is quiesced for restore. Exiting cleanly with Result.retry()")
            return Result.retry()
        }

        val session = sessionManager.session.value as? ClinicSession
        val sessionReady = session != null && session.isAuthorized
        val currentUid = if (sessionReady) session.uid else FirebaseAuth.getInstance().currentUser?.uid
        val activeClinicId = if (sessionReady) session.activeClinicId else null

        if (!sessionReady || activeClinicId.isNullOrBlank() || currentUid.isNullOrBlank()) {
            Log.w("SyncWorker", "Session not ready or clinic blank or uid null. Exiting with Result.retry()")
            return Result.retry()
        }

        pendingPushDao.requeueParkedExpensePushes()

        val pending = pendingPushDao.getProcessablePushes()
        if (pending.isEmpty()) return Result.success()

        Log.d("SyncWorker", "Retrying ${pending.size} processable pending pushes in background")
        var hasNetworkFailure = false
        var hasOtherFailure = false

        pending.forEach { push ->
            try {
                val classification = classifyPush(sessionReady, currentUid, activeClinicId, push.uid, push.clinicId)
                when (classification) {
                    PushClass.WAIT -> {
                        return@forEach
                    }
                    PushClass.BLOCK -> {
                        Log.w("SyncWorker", "Security violation or stale intent: push uid '${push.uid}' / clinic '${push.clinicId}' does not match current session. Marking AUTHORIZATION_BLOCKED.")
                        pendingPushDao.updateStatus(push.id, PendingPushStatus.AUTHORIZATION_BLOCKED)
                        hasOtherFailure = true
                        return@forEach
                    }
                    PushClass.PROCESS -> {
                        // proceed
                    }
                }

                if (push.isDelete) {
                    processDeletePush(push)
                } else {
                    var entity: Any? = null
                    when (push.collection) {
                        "patients" -> entity = dbInstance.patientDao().getAnyByIdOnce(push.clinicId, push.documentId)
                        "ledger_entries" -> entity = dbInstance.ledgerDao().getAnyByIdOnce(push.clinicId, push.documentId)
                        "tooth_records" -> entity = toothRecordRepo.getToothRecordByIdOnce(push.documentId)
                        "visits" -> entity = clinicalRepository.getVisitById(push.documentId)
                        "appointments" -> entity = dbInstance.appointmentDao().getAnyByIdOnce(push.clinicId, push.documentId)
                        "expenses" -> entity = expenseRepository.getExpenseAnyByIdOnce(push.clinicId, push.documentId)
                        "lab_orders" -> entity = dbInstance.labOrderDao().getAnyByIdOnce(push.clinicId, push.documentId)
                        "lab_order_history" -> entity = dbInstance.labOrderHistoryDao().getByIdOnce(push.documentId)
                        "memos" -> entity = dbInstance.memoDao().getAnyByIdOnce(push.documentId)
                        "price_list" -> entity = priceListRepository.getPriceByIdOnce(push.documentId)
                        "audit_logs" -> entity = dbInstance.auditLogDao().getByIdOnce(push.clinicId, push.documentId)
                        "medical_reports" -> entity = patientRepository.getMedicalReportByIdOnce(push.documentId)
                        "media" -> entity = mediaRepo.getMediaByIdOnce(push.documentId)
                        "treatment_cases" -> entity = treatmentCaseRepo.getByIdOnce(push.clinicId, push.documentId)
                        "treatment_recommendations" -> entity = treatmentPlanRepo.getByIdOnce(push.clinicId, push.documentId)
                        "clinical_facts" -> entity = dbInstance.clinicalFactDao().getFactByIdOnce(push.clinicId, push.documentId)
                        "canonical_clinical_findings" -> entity = dbInstance.canonicalProcedureDao().getFindingByIdOnce(push.clinicId, push.documentId)
                        "canonical_tooth_states" -> entity = dbInstance.canonicalProcedureDao().getToothStateByIdOnce(push.clinicId, push.documentId)
                        "canonical_clinical_procedures" -> entity = dbInstance.canonicalProcedureDao().getProcedureByIdOnce(push.clinicId, push.documentId)
                        "patient_allergies" -> entity = dbInstance.patientAllergyDao().getByIdOnce(push.clinicId, push.documentId)
                        "patient_allergy_history" -> entity = dbInstance.patientAllergyDao().getHistoryByIdOnce(push.clinicId, push.documentId)
                        "patient_medications" -> entity = dbInstance.patientMedicationDao().getByIdOnce(push.clinicId, push.documentId)
                        "patient_medication_history" -> entity = dbInstance.patientMedicationDao().getHistoryByIdOnce(push.clinicId, push.documentId)
                        "patient_conditions" -> entity = dbInstance.patientConditionDao().getByIdOnce(push.clinicId, push.documentId)
                        "patient_condition_history" -> entity = dbInstance.patientConditionDao().getHistoryByIdOnce(push.clinicId, push.documentId)
                        "patient_risks" -> entity = dbInstance.patientRiskDao().getByIdOnce(push.clinicId, push.documentId)
                        "patient_risk_history" -> entity = dbInstance.patientRiskDao().getHistoryByIdOnce(push.clinicId, push.documentId)
                        "patient_surgical_history" -> entity = dbInstance.patientSurgicalHistoryDao().getByIdOnce(push.clinicId, push.documentId)
                        "patient_surgical_history_history" -> entity = dbInstance.patientSurgicalHistoryDao().getHistoryByIdOnce(push.clinicId, push.documentId)
                        "tooth_diagnoses" -> entity = dbInstance.toothDiagnosisDao().getByIdOnce(push.documentId)
                        "clinic_diagnosis_catalog" -> entity = dbInstance.clinicDiagnosisCatalogDao().getByIdOnce(push.documentId)
                        "diagnosis_procedure_links" -> entity = dbInstance.diagnosisProcedureLinkDao().getByIdOnce(push.documentId)
                        "clinical_procedures" -> entity = dbInstance.clinicalProcedureDao().getByIdOnce(push.documentId)
                        "treatment_sessions" -> entity = dbInstance.treatmentSessionDao().getByIdOnce(push.documentId)
                        "canals" -> entity = dbInstance.canalDao().getByIdOnce(push.documentId)
                        else -> {
                            Log.w("SyncWorker", "Unsupported collection for push ${push.collection}/${push.documentId}. Marking PERMANENT_FAILURE.")
                            pendingPushDao.updateStatus(push.id, PendingPushStatus.PERMANENT_FAILURE)
                            return@forEach
                        }
                    }

                    if (entity == null) {
                        Log.w("SyncWorker", "Local entity no longer exists for ${push.collection}/${push.documentId}. Parking for review.")
                        pendingPushDao.updateStatus(push.id, PendingPushStatus.PERMANENT_FAILURE)
                        return@forEach
                    } else {
                        val targetClinic = push.clinicId.ifBlank { null }
                        when (push.collection) {
                            "patients" -> syncManager.pushPatient(entity as PatientEntity, targetClinic)
                            "ledger_entries" -> syncManager.pushLedgerEntry(entity as LedgerEntry, targetClinic)
                            "tooth_records" -> syncManager.pushToothRecord(entity as ToothRecordEntity, targetClinic)
                            "visits" -> syncManager.pushVisit(entity as VisitEntity, targetClinic)
                            "appointments" -> syncManager.pushAppointment(entity as AppointmentEntity, targetClinic)
                            "expenses" -> syncManager.pushExpense(entity as ExpenseEntity, targetClinic)
                            "lab_orders" -> syncManager.pushLabOrder(entity as LabOrderEntity, targetClinic)
                            "lab_order_history" -> syncManager.pushLabOrderHistory(entity as LabOrderHistoryEntity, targetClinic)
                            "memos" -> syncManager.pushMemo(entity as MemoEntity, targetClinic)
                            "price_list" -> syncManager.pushPrice(entity as PriceListEntity, targetClinic)
                            "audit_logs" -> syncManager.pushAuditLog(entity as AuditLogEntity, targetClinic)
                            "medical_reports" -> syncManager.pushMedicalReport(entity as MedicalReportEntity, targetClinic)
                            "media" -> syncManager.pushMedia(entity as MediaEntity, targetClinic)
                            "treatment_cases" -> syncManager.pushCase(entity as TreatmentCaseEntity, targetClinic)
                            "treatment_recommendations" -> syncManager.pushRecommendation(entity as TreatmentRecommendationEntity, targetClinic)
                            "clinical_facts" -> syncManager.pushClinicalFact(entity as ClinicalFactEntity, targetClinic)
                            "canonical_clinical_findings" -> syncManager.pushCanonicalFinding(entity as CanonicalClinicalFindingEntity, targetClinic)
                            "canonical_tooth_states" -> syncManager.pushCanonicalToothState(entity as CanonicalToothStateEntity, targetClinic)
                            "canonical_clinical_procedures" -> syncManager.pushCanonicalClinicalProcedure(entity as CanonicalClinicalProcedureEntity, targetClinic)
                            "patient_allergies" -> syncManager.pushPatientAllergy(entity as PatientAllergyEntity, targetClinic)
                            "patient_allergy_history" -> syncManager.pushPatientAllergyHistory(entity as PatientAllergyHistoryEntity, targetClinic)
                            "patient_medications" -> syncManager.pushPatientMedication(entity as PatientMedicationEntity, targetClinic)
                            "patient_medication_history" -> syncManager.pushPatientMedicationHistory(entity as PatientMedicationHistoryEntity, targetClinic)
                            "patient_conditions" -> syncManager.pushPatientCondition(entity as PatientConditionEntity, targetClinic)
                            "patient_condition_history" -> syncManager.pushPatientConditionHistory(entity as PatientConditionHistoryEntity, targetClinic)
                            "patient_risks" -> syncManager.pushPatientRisk(entity as PatientRiskEntity, targetClinic)
                            "patient_risk_history" -> syncManager.pushPatientRiskHistory(entity as PatientRiskHistoryEntity, targetClinic)
                            "patient_surgical_history" -> syncManager.pushPatientSurgicalHistory(entity as PatientSurgicalHistoryEntity, targetClinic)
                            "patient_surgical_history_history" -> syncManager.pushPatientSurgicalHistoryHistory(entity as PatientSurgicalHistoryHistoryEntity, targetClinic)
                            "tooth_diagnoses" -> syncManager.pushToothDiagnosis(entity as ToothDiagnosisEntity, targetClinic)
                            "clinic_diagnosis_catalog" -> syncManager.pushClinicDiagnosisCatalog(entity as ClinicDiagnosisCatalogEntity, targetClinic)
                            "diagnosis_procedure_links" -> syncManager.pushDiagnosisProcedureLink(entity as DiagnosisProcedureLinkEntity, targetClinic)
                            "clinical_procedures" -> syncManager.pushClinicalProcedure(entity as ClinicalProcedureEntity, targetClinic)
                            "treatment_sessions" -> syncManager.pushTreatmentSession(entity as TreatmentSessionEntity, targetClinic)
                            "canals" -> syncManager.pushCanal(entity as CanalEntity, targetClinic)
                            else -> throw IllegalArgumentException("Unknown collection: ${push.collection}")
                        }
                        pendingPushDao.delete(push.id)
                    }
                }
            } catch (e: Exception) {
                if (isNetworkError(e)) {
                    hasNetworkFailure = true
                    Log.w("SyncWorker", "Network error encountered for ${push.collection}/${push.documentId}: ${e.message}")
                } else if (e is IllegalArgumentException && (e.message?.startsWith("Unknown collection:") == true || e.message?.contains("Unknown collection") == true)) {
                    hasOtherFailure = true
                    Log.w("SyncWorker", "Permanent failure: Unsupported collection for push ${push.collection}/${push.documentId}. Marking PERMANENT_FAILURE.")
                    pendingPushDao.updateStatus(push.id, PendingPushStatus.PERMANENT_FAILURE)
                } else {
                    hasOtherFailure = true
                    val newAttempts = push.attempts + 1
                    if (newAttempts >= 8) {
                        Log.w("SyncWorker", "Push attempts reached $newAttempts for ${push.collection}/${push.documentId}. Marking AUTHORIZATION_BLOCKED.")
                        pendingPushDao.updateAttemptsAndStatus(push.id, newAttempts, PendingPushStatus.AUTHORIZATION_BLOCKED)
                    } else {
                        val isPermissionDenied = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                                                 e.message?.contains("PERMISSION_DENIED") == true ||
                                                 e.message?.contains("permission-denied") == true

                        if (isPermissionDenied) {
                            val currentSession = sessionManager.session.value as? ClinicSession
                            val isAuth = currentSession?.isAuthorized == true
                            if (!isAuth) {
                                Log.w("SyncWorker", "Authorization blocked (PERMISSION_DENIED) with unauthorized session for ${push.collection}/${push.documentId}. Marking AUTHORIZATION_BLOCKED.")
                                pendingPushDao.updateAttemptsAndStatus(push.id, newAttempts, PendingPushStatus.AUTHORIZATION_BLOCKED)
                            } else {
                                Log.w("SyncWorker", "Permission denied encountered for ${push.collection}/${push.documentId} while session remains authorized. Preserving push.")
                                pendingPushDao.updateAttemptsAndStatus(push.id, newAttempts, push.status)
                            }
                        } else {
                            Log.e("SyncWorker", "Transient sync failure for ${push.collection}/${push.documentId}: ${e.message}", e)
                            pendingPushDao.updateAttemptsAndStatus(push.id, newAttempts, push.status)
                        }
                    }
                }
            }
        }

        return if (shouldRetryWork(hasOtherFailure, hasNetworkFailure)) Result.retry() else Result.success()
    }

    suspend fun processDeletePush(push: PendingPushEntity) {
        if (push.collection == "ledger_entries") {
            val entity = dbInstance.ledgerDao().getAnyByIdOnce(push.clinicId, push.documentId)
            if (entity == null) {
                pendingPushDao.delete(push.id)
            } else {
                val targetClinic = push.clinicId.ifBlank { null }
                syncManager.pushLedgerEntry(entity, targetClinic)
                pendingPushDao.delete(push.id)
            }
        } else {
            syncManager.pushToCloud(
                collection = push.collection,
                id = push.documentId,
                data = Any(),
                targetClinicId = push.clinicId.ifBlank { null },
                isDelete = true
            )
            pendingPushDao.delete(push.id)
        }
    }

    companion object {
        fun shouldRetryWork(hasOtherFailure: Boolean, hasNetworkFailure: Boolean): Boolean = hasOtherFailure || hasNetworkFailure

        fun isNetworkError(e: Throwable): Boolean {
            if (e is java.io.IOException) return true
            if (e is FirebaseFirestoreException) {
                when (e.code) {
                    FirebaseFirestoreException.Code.UNAVAILABLE,
                    FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                    FirebaseFirestoreException.Code.CANCELLED -> return true
                    else -> {}
                }
            }
            return false
        }

        fun enqueue(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "sync_retry",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun kick(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val builder = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }

            WorkManager.getInstance(context).enqueueUniqueWork(
                "sync_push_now",
                ExistingWorkPolicy.REPLACE,
                builder.build()
            )
        }

        fun shouldTickKick(
            pendingCount: Int,
            online: Boolean,
            sessionAuthorized: Boolean,
            quiesced: Boolean
        ): Boolean {
            return pendingCount > 0 && online && sessionAuthorized && !quiesced
        }

        fun enqueuePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val periodicRequest = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "sync_periodic",
                ExistingPeriodicWorkPolicy.KEEP,
                periodicRequest
            )
        }

        fun classifyPush(
            sessionReady: Boolean,
            currentUid: String?,
            activeClinicId: String?,
            pushUid: String,
            pushClinicId: String
        ): PushClass {
            if (!sessionReady || currentUid.isNullOrBlank() || activeClinicId.isNullOrBlank()) {
                return PushClass.WAIT
            }
            if (pushClinicId.isNotBlank() && pushClinicId != activeClinicId) {
                return PushClass.BLOCK
            }
            if (pushUid.isNotBlank() && pushUid != currentUid) {
                return PushClass.BLOCK
            }
            return PushClass.PROCESS
        }
    }
}

enum class PushClass {
    PROCESS,
    WAIT,
    BLOCK
}
