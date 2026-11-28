package com.aoclinic.data.repo

import com.aoclinic.data.db.*

interface MaintenanceRepository {
    suspend fun performMaintenance()
    suspend fun clearLocalData()
    suspend fun eraseAllClinicDataOnCloud(clinicId: String)
    suspend fun forcePushAllLocalDataToFirebase(targetClinicId: String? = null)
    suspend fun replaceAll(
        patients: List<PatientEntity>,
        visits: List<VisitEntity>,
        toothRecords: List<ToothRecordEntity>,
        media: List<MediaEntity>,
        appointments: List<AppointmentEntity>,
        drugs: List<DrugEntity>,
        labOrders: List<LabOrderEntity>,
        templates: List<NoteTemplateEntity>,
        expenses: List<ExpenseEntity>,
        auditLogs: List<AuditLogEntity>,
        prices: List<PriceListEntity>,
        ledgerEntries: List<LedgerEntry>
    )
}
