package com.aoclinic.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PatientEntity::class,
        AppointmentEntity::class,
        VisitEntity::class,
        ToothRecordEntity::class,
        MediaEntity::class,
        LabOrderEntity::class,
        MedicalReportEntity::class,
        ExpenseEntity::class,
        AuditLogEntity::class,
        MemoEntity::class,
        PriceListEntity::class,
        PendingPushEntity::class,
        LedgerEntry::class,
        ClinicPolicyEntity::class,
        NoteTemplateEntity::class,
        MigrationAnomalyLogEntity::class,
        MigrationQuarantineEntity::class,
        ClinicalProcedureEntity::class,
        TreatmentSessionEntity::class,
        CanalEntity::class,
        CanonicalClinicalProcedureEntity::class,
        CanonicalTreatmentSessionEntity::class,
        CanonicalClinicalFindingEntity::class,
        CanonicalToothStateEntity::class,
        CanonicalAdministrativeArtifactEntity::class,
        CanonicalCrownProcedureEntity::class,
        CanonicalTreatmentPlanEntity::class,
        CanonicalPlanOptionEntity::class,
        CanonicalOptionGroupEntity::class,
        CanonicalPlanPhaseEntity::class,
        CanonicalPlannedTreatmentEntity::class,

        TreatmentRecommendationEntity::class,
        TreatmentCaseEntity::class,
        ClinicSettingsEntity::class,
        LabOrderHistoryEntity::class,
        LabOrderVisitEntity::class,
        ClinicalFactEntity::class,
        PatientAllergyEntity::class,
        PatientAllergyHistoryEntity::class,
        PatientAllergyConflictEntity::class,
        PatientMedicationEntity::class,
        PatientMedicationHistoryEntity::class,
        PatientMedicationConflictEntity::class,
        PatientConditionEntity::class,
        PatientConditionHistoryEntity::class,
        PatientConditionConflictEntity::class,
        PatientRiskEntity::class,
        PatientRiskHistoryEntity::class,
        PatientRiskConflictEntity::class,
        PatientSurgicalHistoryEntity::class,
        PatientSurgicalHistoryHistoryEntity::class,
        PatientSurgicalHistoryConflictEntity::class,
        SyncConflictEntity::class,
        ClinicDiagnosisCatalogEntity::class,
        ToothDiagnosisEntity::class,
        DiagnosisProcedureLinkEntity::class,
        LabEntity::class
    ],
    version = AppDatabase.CURRENT_VERSION,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clinicDiagnosisCatalogDao(): ClinicDiagnosisCatalogDao
    abstract fun toothDiagnosisDao(): ToothDiagnosisDao
    abstract fun diagnosisProcedureLinkDao(): DiagnosisProcedureLinkDao
    abstract fun patientDao(): PatientDao
    abstract fun appointmentDao(): AppointmentDao
    abstract fun visitDao(): VisitDao
    abstract fun toothRecordDao(): ToothRecordDao
    abstract fun mediaDao(): MediaDao
    abstract fun labDao(): LabDao
    abstract fun labOrderDao(): LabOrderDao
    abstract fun medicalReportDao(): MedicalReportDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun memoDao(): MemoDao
    abstract fun priceListDao(): PriceListDao
    abstract fun pendingPushDao(): PendingPushDao
    abstract fun syncConflictDao(): SyncConflictDao
    abstract fun patientAllergyDao(): PatientAllergyDao
    abstract fun patientMedicationDao(): PatientMedicationDao
    abstract fun patientConditionDao(): PatientConditionDao
    abstract fun patientRiskDao(): PatientRiskDao
    abstract fun patientSurgicalHistoryDao(): PatientSurgicalHistoryDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun policyDao(): PolicyDao
    abstract fun noteTemplateDao(): NoteTemplateDao
    abstract fun migrationAnomalyDao(): MigrationAnomalyDao
    abstract fun migrationQuarantineDao(): MigrationQuarantineDao
    abstract fun clinicalProcedureDao(): ClinicalProcedureDao
    abstract fun treatmentSessionDao(): TreatmentSessionDao
    abstract fun canalDao(): CanalDao
    abstract fun canonicalProcedureDao(): CanonicalClinicalProcedureDao
    abstract fun canonicalCrownProcedureDao(): CanonicalCrownProcedureDao

    abstract fun treatmentCaseDao(): TreatmentCaseDao
    abstract fun treatmentRecommendationDao(): TreatmentRecommendationDao
    abstract fun clinicSettingsDao(): ClinicSettingsDao
    abstract fun labOrderHistoryDao(): LabOrderHistoryDao
    abstract fun labOrderVisitDao(): LabOrderVisitDao
    abstract fun clinicalFactDao(): ClinicalFactDao

    companion object {
        const val CURRENT_VERSION = 150
        const val MIN_SUPPORTED_VERSION = 149

        val MIGRATION_149_150 = object : Migration(149, 150) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS sync_intents_v2")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_149_150)
    }
}
