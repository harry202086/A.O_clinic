package com.aoclinic.data.db

import android.util.Log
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
        SyncIntentV2Entity::class,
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
    abstract fun syncIntentV2Dao(): SyncIntentV2Dao
    abstract fun treatmentCaseDao(): TreatmentCaseDao
    abstract fun treatmentRecommendationDao(): TreatmentRecommendationDao
    abstract fun clinicSettingsDao(): ClinicSettingsDao
    abstract fun labOrderHistoryDao(): LabOrderHistoryDao
    abstract fun labOrderVisitDao(): LabOrderVisitDao
    abstract fun clinicalFactDao(): ClinicalFactDao

    companion object {
        const val CURRENT_VERSION = 149

        val MIGRATION_148_149 = object : Migration(148, 149) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 148->149: Add material and notes columns to lab_orders")
                database.execSQL("ALTER TABLE `lab_orders` ADD COLUMN `material` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `lab_orders` ADD COLUMN `notes` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_147_148 = object : Migration(147, 148) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 147->148: Add labs table, update lab_orders columns and map statuses")
                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS `labs` (
                        `id` TEXT NOT NULL PRIMARY KEY,
                        `clinicId` TEXT NOT NULL DEFAULT '',
                        `name` TEXT NOT NULL DEFAULT '',
                        `repName` TEXT NOT NULL DEFAULT '',
                        `repPhone` TEXT NOT NULL DEFAULT '',
                        `notes` TEXT NOT NULL DEFAULT '',
                        `isActive` INTEGER NOT NULL DEFAULT 1,
                        `syncStatus` TEXT NOT NULL DEFAULT 'SYNCED',
                        `lastModifiedBy` TEXT NOT NULL DEFAULT '',
                        `generation` INTEGER NOT NULL DEFAULT 0,
                        `updatedAt` INTEGER NOT NULL DEFAULT 0,
                        `version` INTEGER NOT NULL DEFAULT 0,
                        `isDeleted` INTEGER NOT NULL DEFAULT 0,
                        `deletedAt` INTEGER,
                        `deletedBy` TEXT,
                        `replaySequence` INTEGER NOT NULL DEFAULT 0,
                        `ingestionSequence` INTEGER NOT NULL DEFAULT 0,
                        `logicalClock` INTEGER NOT NULL DEFAULT 0,
                        `sourceDeviceId` TEXT NOT NULL DEFAULT '',
                        `sourceLegacyId` TEXT,
                        `reconstructionBatchId` TEXT,
                        `reconstructedAt` INTEGER
                    )
                """)
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_labs_clinicId` ON `labs` (`clinicId`)")

                database.execSQL("ALTER TABLE `lab_orders` ADD COLUMN `labId` TEXT")
                database.execSQL("ALTER TABLE `lab_orders` ADD COLUMN `paidAt` INTEGER")
                database.execSQL("ALTER TABLE `lab_orders` ADD COLUMN `deliveredToPatientAt` INTEGER")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_labId` ON `lab_orders` (`labId`)")

                val cursor = database.query("SELECT DISTINCT clinicId, labName FROM lab_orders WHERE labName IS NOT NULL AND labName != ''")
                val labMap = mutableMapOf<Pair<String, String>, String>()
                while (cursor.moveToNext()) {
                    val clinicId = cursor.getString(0) ?: ""
                    val labName = cursor.getString(1) ?: ""
                    if (clinicId.isNotBlank() && labName.isNotBlank()) {
                        val key = Pair(clinicId, labName)
                        if (!labMap.containsKey(key)) {
                            val labId = "LAB_MIG_" + java.util.UUID.randomUUID().toString()
                            labMap[key] = labId
                            val now = System.currentTimeMillis()
                            database.execSQL(
                                "INSERT INTO labs (id, clinicId, name, updatedAt) VALUES (?, ?, ?, ?)",
                                arrayOf(labId, clinicId, labName, now)
                            )
                        }
                    }
                }
                cursor.close()

                for ((key, labId) in labMap) {
                    database.execSQL(
                        "UPDATE lab_orders SET labId = ? WHERE clinicId = ? AND labName = ?",
                        arrayOf(labId, key.first, key.second)
                    )
                }

                database.execSQL("""
                    UPDATE lab_orders SET status = CASE 
                        WHEN status = 'CREATED' THEN 'DRAFT'
                        WHEN status = 'SENT' THEN 'SENT'
                        WHEN status = 'RECEIVED' THEN 'RECEIVED'
                        WHEN status = 'ACCEPTED' THEN 'RECEIVED'
                        WHEN status = 'REMAKE_REQUIRED' THEN 'RETURNED_TO_LAB'
                        WHEN status = 'RETURNED_TO_LAB' THEN 'RETURNED_TO_LAB'
                        ELSE 'DRAFT'
                    END
                """)
            }
        }

        val MIGRATION_136_137 = object : Migration(136, 137) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 136->137: Add phone2, phoneOwner, notes, ageMonths to patients table")
                database.execSQL("ALTER TABLE `patients` ADD COLUMN `phoneOwner` TEXT NOT NULL DEFAULT 'PATIENT'")
                database.execSQL("ALTER TABLE `patients` ADD COLUMN `phone2` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patients` ADD COLUMN `notes` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patients` ADD COLUMN `ageMonths` INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_135_136 = object : Migration(135, 136) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 135->136: Add sync_conflicts table and attempts column to pending_pushes")
                database.execSQL("CREATE TABLE IF NOT EXISTS `sync_conflicts` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `collection` TEXT NOT NULL, `docId` TEXT NOT NULL, `localJson` TEXT NOT NULL, `remoteJson` TEXT NOT NULL, `localVersion` INTEGER NOT NULL, `remoteVersion` INTEGER NOT NULL, `localUpdatedAt` INTEGER NOT NULL, `remoteUpdatedAt` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `resolution` TEXT, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_conflicts_clinicId_resolvedAt` ON `sync_conflicts` (`clinicId`, `resolvedAt`)")
                database.execSQL("ALTER TABLE `pending_pushes` ADD COLUMN `attempts` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_132_133 = object : Migration(132, 133) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 132->133: Add ageAtEvent, ageRangeStart, ageRangeEnd to patient_surgical_histories, patient_surgical_history_history, patient_surgical_history_conflicts")
                database.execSQL("ALTER TABLE `patient_surgical_histories` ADD COLUMN `ageAtEvent` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_histories` ADD COLUMN `ageRangeStart` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_histories` ADD COLUMN `ageRangeEnd` INTEGER DEFAULT NULL")

                database.execSQL("ALTER TABLE `patient_surgical_history_history` ADD COLUMN `ageAtEvent` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_history_history` ADD COLUMN `ageRangeStart` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_history_history` ADD COLUMN `ageRangeEnd` INTEGER DEFAULT NULL")

                database.execSQL("ALTER TABLE `patient_surgical_history_conflicts` ADD COLUMN `localAgeAtEvent` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_history_conflicts` ADD COLUMN `localAgeRangeStart` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_history_conflicts` ADD COLUMN `localAgeRangeEnd` INTEGER DEFAULT NULL")

                database.execSQL("ALTER TABLE `patient_surgical_history_conflicts` ADD COLUMN `conflictingAgeAtEvent` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_history_conflicts` ADD COLUMN `conflictingAgeRangeStart` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_surgical_history_conflicts` ADD COLUMN `conflictingAgeRangeEnd` INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_131_132 = object : Migration(131, 132) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 131->132: Add patient_surgical_histories, patient_surgical_history_history, patient_surgical_history_conflicts tables")
                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_surgical_histories` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `procedureName` TEXT NOT NULL, `normalizedName` TEXT, `bodySite` TEXT, `datePrecision` TEXT NOT NULL, `eventDate` INTEGER, `eventYear` INTEGER, `approximateDateText` TEXT, `facilityName` TEXT, `surgeonName` TEXT, `indication` TEXT, `outcome` TEXT, `complications` TEXT, `notes` TEXT, `verificationStatus` TEXT NOT NULL, `provenanceSource` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_histories_clinicId` ON `patient_surgical_histories` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_histories_patientId` ON `patient_surgical_histories` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_histories_verificationStatus` ON `patient_surgical_histories` (`verificationStatus`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_surgical_history_history` (`id` TEXT NOT NULL, `surgicalHistoryId` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `eventType` TEXT NOT NULL, `oldStatus` TEXT, `newStatus` TEXT, `oldVerificationState` TEXT, `newVerificationState` TEXT, `provenanceSource` TEXT NOT NULL, `oldValue` TEXT, `newValue` TEXT, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `notes` TEXT NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_history_history_clinicId` ON `patient_surgical_history_history` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_history_history_patientId` ON `patient_surgical_history_history` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_history_history_surgicalHistoryId` ON `patient_surgical_history_history` (`surgicalHistoryId`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_surgical_history_conflicts` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `surgicalHistoryId` TEXT NOT NULL, `localRevisionId` TEXT NOT NULL, `remoteRevisionId` TEXT NOT NULL, `commonAncestorRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `conflictState` TEXT NOT NULL, `localProcedureName` TEXT NOT NULL, `localBodySite` TEXT, `localDatePrecision` TEXT NOT NULL, `localEventDate` INTEGER, `localEventYear` INTEGER, `localApproximateDateText` TEXT, `localFacilityName` TEXT, `localSurgeonName` TEXT, `localIndication` TEXT, `localOutcome` TEXT, `localComplications` TEXT, `localNotes` TEXT, `localVerificationStatus` TEXT NOT NULL, `localProvenanceSource` TEXT NOT NULL, `conflictingProcedureName` TEXT NOT NULL, `conflictingBodySite` TEXT, `conflictingDatePrecision` TEXT NOT NULL, `conflictingEventDate` INTEGER, `conflictingEventYear` INTEGER, `conflictingApproximateDateText` TEXT, `conflictingFacilityName` TEXT, `conflictingSurgeonName` TEXT, `conflictingIndication` TEXT, `conflictingOutcome` TEXT, `conflictingComplications` TEXT, `conflictingNotes` TEXT, `conflictingVerificationStatus` TEXT NOT NULL, `conflictingProvenanceSource` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `resolvedBy` TEXT, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_history_conflicts_clinicId` ON `patient_surgical_history_conflicts` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_history_conflicts_patientId` ON `patient_surgical_history_conflicts` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_surgical_history_conflicts_surgicalHistoryId` ON `patient_surgical_history_conflicts` (`surgicalHistoryId`)")
            }
        }

        val MIGRATION_130_131 = object : Migration(130, 131) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 130->131: Add automation-first metadata columns to patient_risks and patient_risk_history")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `basisFactReferencesJson` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `ruleId` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `ruleVersion` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `evaluatedAt` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `reviewedByActorId` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `reviewedByActorName` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `reviewedAt` INTEGER DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `isSuppressed` INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE `patient_risks` ADD COLUMN `suppressionReason` TEXT DEFAULT NULL")

                database.execSQL("ALTER TABLE `patient_risk_history` ADD COLUMN `basisFactReferencesJson` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risk_history` ADD COLUMN `ruleId` TEXT DEFAULT NULL")
                database.execSQL("ALTER TABLE `patient_risk_history` ADD COLUMN `ruleVersion` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_129_130 = object : Migration(129, 130) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 129->130: Add patient_risks, patient_risk_history, patient_risk_conflicts tables")
                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_risks` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `riskName` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `riskCategory` TEXT NOT NULL, `clinicalStatus` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `severity` TEXT NOT NULL, `onsetDate` INTEGER NOT NULL, `clearanceDate` INTEGER, `notes` TEXT NOT NULL, `provenanceSource` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risks_clinicId` ON `patient_risks` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risks_patientId` ON `patient_risks` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risks_clinicalStatus` ON `patient_risks` (`clinicalStatus`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risks_verificationStatus` ON `patient_risks` (`verificationStatus`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_risk_history` (`id` TEXT NOT NULL, `riskId` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `eventType` TEXT NOT NULL, `oldStatus` TEXT, `newStatus` TEXT, `oldVerificationState` TEXT, `newVerificationState` TEXT, `provenanceSource` TEXT NOT NULL, `oldValue` TEXT, `newValue` TEXT, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `notes` TEXT NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risk_history_clinicId` ON `patient_risk_history` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risk_history_patientId` ON `patient_risk_history` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risk_history_riskId` ON `patient_risk_history` (`riskId`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_risk_conflicts` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `riskId` TEXT NOT NULL, `localRevisionId` TEXT NOT NULL, `remoteRevisionId` TEXT NOT NULL, `commonAncestorRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `conflictState` TEXT NOT NULL, `localRiskName` TEXT NOT NULL, `localClinicalStatus` TEXT NOT NULL, `localVerificationStatus` TEXT NOT NULL, `localSeverity` TEXT NOT NULL, `localRiskCategory` TEXT NOT NULL, `localOnsetDate` INTEGER NOT NULL, `localClearanceDate` INTEGER, `localNotes` TEXT NOT NULL, `localProvenanceSource` TEXT NOT NULL, `conflictingRiskName` TEXT NOT NULL, `conflictingClinicalStatus` TEXT NOT NULL, `conflictingVerificationStatus` TEXT NOT NULL, `conflictingSeverity` TEXT NOT NULL, `conflictingRiskCategory` TEXT NOT NULL, `conflictingOnsetDate` INTEGER NOT NULL, `conflictingClearanceDate` INTEGER, `conflictingNotes` TEXT NOT NULL, `conflictingProvenanceSource` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `resolvedBy` TEXT, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risk_conflicts_clinicId` ON `patient_risk_conflicts` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risk_conflicts_patientId` ON `patient_risk_conflicts` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_risk_conflicts_riskId` ON `patient_risk_conflicts` (`riskId`)")
            }
        }

        val MIGRATION_128_129 = object : Migration(128, 129) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 128->129: Add patient_conditions, patient_condition_history, patient_condition_conflicts tables")
                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_conditions` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `conditionName` TEXT NOT NULL, `normalizedName` TEXT NOT NULL, `clinicalStatus` TEXT NOT NULL, `verificationStatus` TEXT NOT NULL, `severity` TEXT NOT NULL, `onsetDate` INTEGER NOT NULL, `abatementDate` INTEGER, `notes` TEXT NOT NULL, `provenanceSource` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_conditions_clinicId` ON `patient_conditions` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_conditions_patientId` ON `patient_conditions` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_conditions_clinicalStatus` ON `patient_conditions` (`clinicalStatus`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_conditions_verificationStatus` ON `patient_conditions` (`verificationStatus`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_condition_history` (`id` TEXT NOT NULL, `conditionId` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `eventType` TEXT NOT NULL, `oldStatus` TEXT, `newStatus` TEXT, `oldVerificationState` TEXT, `newVerificationState` TEXT, `provenanceSource` TEXT NOT NULL, `oldValue` TEXT, `newValue` TEXT, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `notes` TEXT NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_condition_history_clinicId` ON `patient_condition_history` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_condition_history_patientId` ON `patient_condition_history` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_condition_history_conditionId` ON `patient_condition_history` (`conditionId`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_condition_conflicts` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `conditionId` TEXT NOT NULL, `localRevisionId` TEXT NOT NULL, `remoteRevisionId` TEXT NOT NULL, `commonAncestorRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `conflictState` TEXT NOT NULL, `localConditionName` TEXT NOT NULL, `localClinicalStatus` TEXT NOT NULL, `localVerificationStatus` TEXT NOT NULL, `localSeverity` TEXT NOT NULL, `localOnsetDate` INTEGER NOT NULL, `localAbatementDate` INTEGER, `localNotes` TEXT NOT NULL, `localProvenanceSource` TEXT NOT NULL, `conflictingConditionName` TEXT NOT NULL, `conflictingClinicalStatus` TEXT NOT NULL, `conflictingVerificationStatus` TEXT NOT NULL, `conflictingSeverity` TEXT NOT NULL, `conflictingOnsetDate` INTEGER NOT NULL, `conflictingAbatementDate` INTEGER, `conflictingNotes` TEXT NOT NULL, `conflictingProvenanceSource` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `resolvedBy` TEXT, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_condition_conflicts_clinicId` ON `patient_condition_conflicts` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_condition_conflicts_patientId` ON `patient_condition_conflicts` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_condition_conflicts_conditionId` ON `patient_condition_conflicts` (`conditionId`)")
            }
        }

        val MIGRATION_127_128 = object : Migration(127, 128) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 127->128: Recreate patient_medication_conflicts with full snapshot fields")
                database.execSQL("DROP TABLE IF EXISTS `patient_medication_conflicts`")
                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_medication_conflicts` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `medicationId` TEXT NOT NULL, `localRevisionId` TEXT NOT NULL, `remoteRevisionId` TEXT NOT NULL, `commonAncestorRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `conflictState` TEXT NOT NULL, `localMedicationName` TEXT NOT NULL, `localDose` TEXT NOT NULL, `localUnit` TEXT NOT NULL, `localRoute` TEXT NOT NULL, `localFrequency` TEXT NOT NULL, `localIndication` TEXT NOT NULL, `localStartDate` INTEGER NOT NULL, `localStopDate` INTEGER, `localStatus` TEXT NOT NULL, `localNotes` TEXT NOT NULL, `localVerificationState` TEXT NOT NULL, `localProvenanceSource` TEXT NOT NULL, `conflictingMedicationName` TEXT NOT NULL, `conflictingDose` TEXT NOT NULL, `conflictingUnit` TEXT NOT NULL, `conflictingRoute` TEXT NOT NULL, `conflictingFrequency` TEXT NOT NULL, `conflictingIndication` TEXT NOT NULL, `conflictingStartDate` INTEGER NOT NULL, `conflictingStopDate` INTEGER, `conflictingStatus` TEXT NOT NULL, `conflictingNotes` TEXT NOT NULL, `conflictingVerificationState` TEXT NOT NULL, `conflictingProvenanceSource` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `resolvedBy` TEXT, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_conflicts_clinicId` ON `patient_medication_conflicts` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_conflicts_patientId` ON `patient_medication_conflicts` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_conflicts_medicationId` ON `patient_medication_conflicts` (`medicationId`)")
            }
        }

        val MIGRATION_126_127 = object : Migration(126, 127) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 126->127: Add patient_medications, patient_medication_history, patient_medication_conflicts tables")
                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_medications` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `medicationName` TEXT NOT NULL, `dose` TEXT NOT NULL, `unit` TEXT NOT NULL, `route` TEXT NOT NULL, `frequency` TEXT NOT NULL, `indication` TEXT NOT NULL, `startDate` INTEGER NOT NULL, `stopDate` INTEGER, `status` TEXT NOT NULL, `verificationState` TEXT NOT NULL, `notes` TEXT NOT NULL, `provenanceSource` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medications_clinicId` ON `patient_medications` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medications_patientId` ON `patient_medications` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medications_status` ON `patient_medications` (`status`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medications_verificationState` ON `patient_medications` (`verificationState`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_medication_history` (`id` TEXT NOT NULL, `medicationId` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `eventType` TEXT NOT NULL, `oldStatus` TEXT, `newStatus` TEXT, `oldVerificationState` TEXT, `newVerificationState` TEXT, `provenanceSource` TEXT NOT NULL, `oldValue` TEXT, `newValue` TEXT, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `notes` TEXT NOT NULL, `revisionId` TEXT NOT NULL, `parentRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_history_clinicId` ON `patient_medication_history` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_history_patientId` ON `patient_medication_history` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_history_medicationId` ON `patient_medication_history` (`medicationId`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_medication_conflicts` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `medicationId` TEXT NOT NULL, `localRevisionId` TEXT NOT NULL, `remoteRevisionId` TEXT NOT NULL, `commonAncestorRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `conflictState` TEXT NOT NULL, `conflictingMedicationName` TEXT NOT NULL, `conflictingStatus` TEXT NOT NULL, `localMedicationName` TEXT NOT NULL, `localStatus` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `resolvedBy` TEXT, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_conflicts_clinicId` ON `patient_medication_conflicts` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_conflicts_patientId` ON `patient_medication_conflicts` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_medication_conflicts_medicationId` ON `patient_medication_conflicts` (`medicationId`)")
            }
        }

        val MIGRATION_123_124 = object : Migration(123, 124) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 123->124: Add performedProcedureId column to canonical_planned_treatments table")
                db.execSQL("ALTER TABLE canonical_planned_treatments ADD COLUMN performedProcedureId TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_planned_treatments_performedProcedureId` ON `canonical_planned_treatments` (`performedProcedureId`)")
            }
        }

        val MIGRATION_124_125 = object : Migration(124, 125) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 124->125: Add patient_allergies and patient_allergy_history tables")
                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_allergies` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `allergen` TEXT NOT NULL, `allergyType` TEXT NOT NULL, `reactionDescription` TEXT NOT NULL, `severity` TEXT NOT NULL, `verificationState` TEXT NOT NULL, `lifecycleState` TEXT NOT NULL, `provenanceSource` TEXT NOT NULL, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_clinicId` ON `patient_allergies` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_patientId` ON `patient_allergies` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_verificationState` ON `patient_allergies` (`verificationState`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_lifecycleState` ON `patient_allergies` (`lifecycleState`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_allergy_history` (`id` TEXT NOT NULL, `allergyId` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `eventType` TEXT NOT NULL, `oldValue` TEXT, `newValue` TEXT, `actorId` TEXT NOT NULL, `actorName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `notes` TEXT NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergy_history_clinicId` ON `patient_allergy_history` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergy_history_patientId` ON `patient_allergy_history` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergy_history_allergyId` ON `patient_allergy_history` (`allergyId`)")
            }
        }

        val MIGRATION_125_126 = object : Migration(125, 126) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 125->126: Add patient_allergy_conflicts table")
                database.execSQL("CREATE TABLE IF NOT EXISTS `patient_allergy_conflicts` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `allergyId` TEXT NOT NULL, `localRevisionId` TEXT NOT NULL, `remoteRevisionId` TEXT NOT NULL, `commonAncestorRevisionId` TEXT, `sourceDeviceId` TEXT NOT NULL, `conflictState` TEXT NOT NULL, `conflictingAllergen` TEXT NOT NULL, `conflictingReaction` TEXT NOT NULL, `conflictingVerificationState` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `resolvedAt` INTEGER, `resolvedBy` TEXT, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergy_conflicts_clinicId` ON `patient_allergy_conflicts` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergy_conflicts_patientId` ON `patient_allergy_conflicts` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergy_conflicts_allergyId` ON `patient_allergy_conflicts` (`allergyId`)")
            }
        }

        val MIGRATION_122_123 = object : Migration(122, 123) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 122->123: Add status and attendingProviderId columns to visits table and backfill canonical encounter status deterministically")
                db.execSQL("ALTER TABLE visits ADD COLUMN status TEXT NOT NULL DEFAULT 'OPEN'")
                db.execSQL("ALTER TABLE visits ADD COLUMN attendingProviderId TEXT DEFAULT NULL")
                db.execSQL("UPDATE visits SET status = 'COMPLETED' WHERE isClosed = 1")
                db.execSQL("UPDATE visits SET status = 'UNKNOWN' WHERE isClosed = 0")
            }
        }

        val MIGRATION_121_122 = object : Migration(121, 122) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 121->122: Add clinical_facts table and backfill proven canonical findings and tooth states")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `clinical_facts` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `factType` TEXT NOT NULL,
                        `sourceRecordId` TEXT NOT NULL,
                        `subjectJson` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `actorId` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clinical_facts_clinicId` ON `clinical_facts` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clinical_facts_patientId` ON `clinical_facts` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clinical_facts_sourceRecordId` ON `clinical_facts` (`sourceRecordId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clinical_facts_factType` ON `clinical_facts` (`factType`)")

                // Findings backfill
                db.query("""
                    SELECT 'FACT_' || id, clinicId, patientId, CASE WHEN id LIKE 'CF_%' THEN SUBSTR(id, 4) ELSE id END, siteJson, findingType, description, detailsJson, timestamp 
                    FROM canonical_clinical_findings 
                    WHERE timestamp > 0 AND clinicId IS NOT NULL AND clinicId != '' AND patientId IS NOT NULL AND patientId != ''
                """).use { cursor ->
                    while (cursor.moveToNext()) {
                        val factId = cursor.getString(0)
                        val clinicId = cursor.getString(1)
                        val patientId = cursor.getString(2)
                        val sourceRecordId = cursor.getString(3)
                        val siteJson = cursor.getString(4)
                        val findingType = cursor.getString(5)
                        val description = cursor.getString(6)
                        val detailsJson = cursor.getString(7)
                        val timestamp = cursor.getLong(8)

                        val payloadJson = kotlinx.serialization.json.buildJsonObject {
                            put("findingType", kotlinx.serialization.json.JsonPrimitive(findingType))
                            put("description", kotlinx.serialization.json.JsonPrimitive(description))
                            put("detailsJson", kotlinx.serialization.json.JsonPrimitive(detailsJson))
                        }.toString()

                        db.execSQL(
                            "INSERT OR IGNORE INTO `clinical_facts` (`id`, `clinicId`, `patientId`, `factType`, `sourceRecordId`, `subjectJson`, `payloadJson`, `timestamp`, `actorId`, `version`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(factId, clinicId, patientId, "CLINICAL_FINDING", sourceRecordId, siteJson, payloadJson, timestamp, "", 1L)
                        )
                    }
                }

                // Tooth states backfill
                db.query("""
                    SELECT 'FACT_' || id, clinicId, patientId, CASE WHEN id LIKE 'CS_%' THEN SUBSTR(id, 4) WHEN id LIKE 'CTS_%' THEN id ELSE id END, toothNumber, typeof(toothNumber), status, detailsJson, updatedAt 
                    FROM canonical_tooth_states 
                    WHERE updatedAt > 0 AND clinicId IS NOT NULL AND clinicId != '' AND patientId IS NOT NULL AND patientId != ''
                """).use { cursor ->
                    while (cursor.moveToNext()) {
                        val factId = cursor.getString(0)
                        val clinicId = cursor.getString(1)
                        val patientId = cursor.getString(2)
                        val sourceRecordId = cursor.getString(3)
                        val typeofVal = cursor.getString(5)
                        val status = cursor.getString(6)
                        val detailsJson = cursor.getString(7)
                        val timestamp = cursor.getLong(8)

                        val subjectJson = kotlinx.serialization.json.buildJsonObject {
                            val tn = when (typeofVal) {
                                "integer" -> kotlinx.serialization.json.JsonPrimitive(cursor.getLong(4))
                                "real" -> kotlinx.serialization.json.JsonPrimitive(cursor.getDouble(4))
                                "text" -> kotlinx.serialization.json.JsonPrimitive(cursor.getString(4))
                                else -> kotlinx.serialization.json.JsonNull
                            }
                            put("toothNumber", tn)
                        }.toString()

                        val payloadJson = kotlinx.serialization.json.buildJsonObject {
                            put("status", kotlinx.serialization.json.JsonPrimitive(status))
                            put("detailsJson", kotlinx.serialization.json.JsonPrimitive(detailsJson))
                        }.toString()

                        db.execSQL(
                            "INSERT OR IGNORE INTO `clinical_facts` (`id`, `clinicId`, `patientId`, `factType`, `sourceRecordId`, `subjectJson`, `payloadJson`, `timestamp`, `actorId`, `version`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                            arrayOf<Any>(factId, clinicId, patientId, "TOOTH_CONDITION", sourceRecordId, subjectJson, payloadJson, timestamp, "", 1L)
                        )
                    }
                }
            }
        }

        val MIGRATION_120_121 = object : Migration(120, 121) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 120->121: Add detailsJson to canonical_clinical_findings and canonical_tooth_states")
                db.execSQL("ALTER TABLE `canonical_clinical_findings` ADD COLUMN `detailsJson` TEXT NOT NULL DEFAULT '{}'")
                db.execSQL("ALTER TABLE `canonical_tooth_states` ADD COLUMN `detailsJson` TEXT NOT NULL DEFAULT '{}'")
            }
        }

        val MIGRATION_119_120 = object : Migration(119, 120) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 119->120: Add treatment planning canonical tables")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_treatment_plans` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `treatmentCaseId` TEXT,
                        `status` TEXT NOT NULL,
                        `title` TEXT,
                        `description` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `createdBy` TEXT NOT NULL,
                        `updatedBy` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `migrationLineageJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_treatment_plans_clinicId` ON `canonical_treatment_plans` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_treatment_plans_patientId` ON `canonical_treatment_plans` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_treatment_plans_treatmentCaseId` ON `canonical_treatment_plans` (`treatmentCaseId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_plan_options` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `optionGroupId` TEXT,
                        `title` TEXT NOT NULL,
                        `description` TEXT,
                        `sequence` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `createdBy` TEXT NOT NULL,
                        `updatedBy` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `migrationLineageJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_plan_options_clinicId` ON `canonical_plan_options` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_plan_options_planId` ON `canonical_plan_options` (`planId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_plan_options_optionGroupId` ON `canonical_plan_options` (`optionGroupId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_option_groups` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `description` TEXT,
                        `selectionPolicy` TEXT NOT NULL,
                        `sequence` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `createdBy` TEXT NOT NULL,
                        `updatedBy` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `migrationLineageJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_option_groups_clinicId` ON `canonical_option_groups` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_option_groups_planId` ON `canonical_option_groups` (`planId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_plan_phases` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `optionId` TEXT,
                        `title` TEXT NOT NULL,
                        `description` TEXT,
                        `sequence` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `createdBy` TEXT NOT NULL,
                        `updatedBy` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `migrationLineageJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_plan_phases_clinicId` ON `canonical_plan_phases` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_plan_phases_planId` ON `canonical_plan_phases` (`planId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_plan_phases_optionId` ON `canonical_plan_phases` (`optionId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_planned_treatments` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `optionId` TEXT,
                        `phaseId` TEXT,
                        `optionGroupId` TEXT,
                        `treatmentCaseId` TEXT,
                        `plannedTreatmentType` TEXT NOT NULL,
                        `clinicalContextJson` TEXT NOT NULL,
                        `clinicalPayloadJson` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `createdBy` TEXT NOT NULL,
                        `updatedBy` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `migrationLineageJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_planned_treatments_clinicId` ON `canonical_planned_treatments` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_planned_treatments_patientId` ON `canonical_planned_treatments` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_planned_treatments_planId` ON `canonical_planned_treatments` (`planId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_planned_treatments_optionId` ON `canonical_planned_treatments` (`optionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_planned_treatments_phaseId` ON `canonical_planned_treatments` (`phaseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_planned_treatments_treatmentCaseId` ON `canonical_planned_treatments` (`treatmentCaseId`)")
            }
        }

        val MIGRATION_118_119 = object : Migration(118, 119) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 118->119: Add canonical_crown_procedures table")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_crown_procedures` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `visitId` TEXT,
                        `caseId` TEXT,
                        `contextJson` TEXT NOT NULL,
                        `lifecycle` TEXT NOT NULL,
                        `crownPayloadJson` TEXT NOT NULL,
                        `version` INTEGER NOT NULL,
                        `logicalClock` INTEGER NOT NULL,
                        `sourceDeviceId` TEXT NOT NULL,
                        `migrationLineageId` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_crown_procedures_clinicId` ON `canonical_crown_procedures` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_crown_procedures_patientId` ON `canonical_crown_procedures` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_crown_procedures_visitId` ON `canonical_crown_procedures` (`visitId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_crown_procedures_caseId` ON `canonical_crown_procedures` (`caseId`)")
            }
        }

        val MIGRATION_117_118 = object : Migration(117, 118) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 117->118: Add prescriptionSnapshotJson column to lab_orders table")
                db.execSQL("ALTER TABLE `lab_orders` ADD COLUMN `prescriptionSnapshotJson` TEXT;")
            }
        }

        val MIGRATION_116_117 = object : Migration(116, 117) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 116->117: Change lab_orders.cost from REAL NOT NULL to REAL NULL (migrating historical 0.0 to NULL)")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `lab_orders_new` (
                        `id` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `patientName` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `procedureId` TEXT,
                        `caseId` TEXT,
                        `visitId` TEXT,
                        `labName` TEXT NOT NULL,
                        `labPhone` TEXT NOT NULL,
                        `workType` TEXT NOT NULL,
                        `units` INTEGER NOT NULL,
                        `cost` REAL,
                        `wasDeductedFromWallet` INTEGER NOT NULL,
                        `toothNumbers` TEXT NOT NULL,
                        `shade` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `sentDate` INTEGER NOT NULL,
                        `expectedDate` INTEGER NOT NULL,
                        `receivedDate` INTEGER,
                        `deliveredDate` INTEGER,
                        `status` TEXT NOT NULL,
                        `remakeCount` INTEGER NOT NULL,
                        `doctorReviewStatus` TEXT NOT NULL,
                        `rejectionReason` TEXT,
                        `orderImageUrl` TEXT,
                        `prosthesisImageUrl` TEXT,
                        `preInsertionImageUrl` TEXT,
                        `postInsertionImageUrl` TEXT,
                        `resultImageUrl` TEXT,
                        `returnReason` TEXT,
                        `syncStatus` TEXT NOT NULL,
                        `lastModifiedBy` TEXT NOT NULL,
                        `generation` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `version` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL,
                        `deletedAt` INTEGER,
                        `deletedBy` TEXT,
                        `replaySequence` INTEGER NOT NULL,
                        `ingestionSequence` INTEGER NOT NULL,
                        `logicalClock` INTEGER NOT NULL,
                        `sourceDeviceId` TEXT NOT NULL,
                        `sourceLegacyId` TEXT,
                        `reconstructionBatchId` TEXT,
                        `reconstructedAt` INTEGER,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("""
                    INSERT INTO lab_orders_new (
                        id, patientId, patientName, clinicId, procedureId, caseId, visitId,
                        labName, labPhone, workType, units, cost, wasDeductedFromWallet,
                        toothNumbers, shade, category, sentDate, expectedDate, receivedDate,
                        deliveredDate, status, remakeCount, doctorReviewStatus, rejectionReason,
                        orderImageUrl, prosthesisImageUrl, preInsertionImageUrl, postInsertionImageUrl,
                        resultImageUrl, returnReason, syncStatus, lastModifiedBy, generation,
                        updatedAt, version, isDeleted, deletedAt, deletedBy, replaySequence,
                        ingestionSequence, logicalClock, sourceDeviceId, sourceLegacyId,
                        reconstructionBatchId, reconstructedAt
                    )
                    SELECT 
                        id, patientId, patientName, clinicId, procedureId, caseId, visitId,
                        labName, labPhone, workType, units, 
                        CASE WHEN cost = 0.0 THEN NULL ELSE cost END, 
                        wasDeductedFromWallet,
                        toothNumbers, shade, category, sentDate, expectedDate, receivedDate,
                        deliveredDate, status, remakeCount, doctorReviewStatus, rejectionReason,
                        orderImageUrl, prosthesisImageUrl, preInsertionImageUrl, postInsertionImageUrl,
                        resultImageUrl, returnReason, syncStatus, lastModifiedBy, generation,
                        updatedAt, version, isDeleted, deletedAt, deletedBy, replaySequence,
                        ingestionSequence, logicalClock, sourceDeviceId, sourceLegacyId,
                        reconstructionBatchId, reconstructedAt
                    FROM lab_orders
                """)
                db.execSQL("DROP TABLE lab_orders")
                db.execSQL("ALTER TABLE lab_orders_new RENAME TO lab_orders")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_clinicId` ON `lab_orders` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_patientId` ON `lab_orders` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_procedureId` ON `lab_orders` (`procedureId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_caseId` ON `lab_orders` (`caseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_visitId` ON `lab_orders` (`visitId`)")
            }
        }
        val MIGRATION_115_116 = object : Migration(115, 116) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 115->116: Adding clinicalSnapshotJson to treatment_sessions table")
                db.execSQL("ALTER TABLE treatment_sessions ADD COLUMN clinicalSnapshotJson TEXT DEFAULT NULL")
            }
        }
        val MIGRATION_114_115 = object : Migration(114, 115) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 114->115: Re-targeting treatment_sessions foreign key from clinical_procedures to tooth_records")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `treatment_sessions_new` (
                        `id` TEXT NOT NULL,
                        `procedureId` TEXT NOT NULL,
                        `visitId` TEXT NOT NULL DEFAULT '',
                        `timestamp` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`procedureId`) REFERENCES `tooth_records`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """)
                db.execSQL("""
                    INSERT INTO treatment_sessions_new (id, procedureId, visitId, timestamp, notes)
                    SELECT id, procedureId, visitId, timestamp, notes FROM treatment_sessions
                """)
                db.execSQL("DROP TABLE treatment_sessions")
                db.execSQL("ALTER TABLE treatment_sessions_new RENAME TO treatment_sessions")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_sessions_procedureId` ON `treatment_sessions` (`procedureId`)")
            }
        }
        val MIGRATION_113_114 = object : Migration(113, 114) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 113->114: Adding visitId to treatment_sessions table")
                db.execSQL("ALTER TABLE treatment_sessions ADD COLUMN visitId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE treatment_sessions SET visitId = (SELECT visitId FROM clinical_procedures WHERE clinical_procedures.id = treatment_sessions.procedureId) WHERE procedureId IN (SELECT id FROM clinical_procedures)")
            }
        }
        val MIGRATION_112_113 = object : Migration(112, 113) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 112->113: Add status column to pending_pushes")
                db.execSQL("ALTER TABLE pending_pushes ADD COLUMN status TEXT NOT NULL DEFAULT 'PENDING'")
            }
        }
        val MIGRATION_111_112 = object : Migration(111, 112) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 111->112: Deterministic media migration & patientId backfill")
                db.execSQL("""
                    UPDATE media 
                    SET patientId = (SELECT patientId FROM visits WHERE visits.id = media.visitId AND visits.clinicId = media.clinicId)
                    WHERE media.patientId = '' 
                      AND media.visitId IS NOT NULL 
                      AND media.visitId != '' 
                      AND EXISTS (SELECT 1 FROM visits WHERE visits.id = media.visitId AND visits.clinicId = media.clinicId)
                """)

                db.execSQL("""
                    UPDATE media 
                    SET patientId = visitId, visitId = ''
                    WHERE media.patientId = '' 
                      AND media.visitId IS NOT NULL 
                      AND media.visitId != '' 
                      AND EXISTS (SELECT 1 FROM patients WHERE patients.id = media.visitId AND patients.clinicId = media.clinicId)
                """)
            }
        }
        val MIGRATION_110_111 = object : Migration(110, 111) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 110->111: Phase 6 Lab & Media schema upgrades")
                db.execSQL("ALTER TABLE media ADD COLUMN patientId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE media ADD COLUMN procedureId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE media ADD COLUMN caseId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE media ADD COLUMN labOrderId TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_patientId` ON `media` (`patientId`)")

                db.execSQL("UPDATE media SET patientId = (SELECT patientId FROM visits WHERE visits.id = media.visitId) WHERE visitId IS NOT NULL AND visitId != '' AND EXISTS (SELECT 1 FROM visits WHERE visits.id = media.visitId)")

                db.execSQL("ALTER TABLE lab_orders ADD COLUMN caseId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE lab_orders ADD COLUMN visitId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE lab_orders ADD COLUMN remakeCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE lab_orders ADD COLUMN doctorReviewStatus TEXT NOT NULL DEFAULT 'PENDING'")
                db.execSQL("ALTER TABLE lab_orders ADD COLUMN rejectionReason TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_caseId` ON `lab_orders` (`caseId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_visitId` ON `lab_orders` (`visitId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `lab_order_history` (
                        `id` TEXT NOT NULL,
                        `labOrderId` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `eventType` TEXT NOT NULL,
                        `fieldChanged` TEXT DEFAULT NULL,
                        `oldValue` TEXT DEFAULT NULL,
                        `newValue` TEXT DEFAULT NULL,
                        `cycleNumber` INTEGER NOT NULL DEFAULT 0,
                        `actorId` TEXT NOT NULL DEFAULT '',
                        `actorName` TEXT NOT NULL DEFAULT '',
                        `timestamp` INTEGER NOT NULL DEFAULT 0,
                        `notes` TEXT DEFAULT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_order_history_labOrderId` ON `lab_order_history` (`labOrderId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_order_history_clinicId` ON `lab_order_history` (`clinicId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `lab_order_visits` (
                        `labOrderId` TEXT NOT NULL,
                        `visitId` TEXT NOT NULL,
                        PRIMARY KEY(`labOrderId`, `visitId`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_order_visits_visitId` ON `lab_order_visits` (`visitId`)")
            }
        }

        val MIGRATION_109_110 = object : Migration(109, 110) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 109->110: Adding patientId to expenses table")
                db.execSQL("ALTER TABLE expenses ADD COLUMN patientId TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_patientId` ON `expenses` (`patientId`)")
            }
        }

        val MIGRATION_108_109 = object : Migration(108, 109) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 108->109: Adding procedureId and labOrderId to expenses table")
                db.execSQL("ALTER TABLE expenses ADD COLUMN procedureId TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE expenses ADD COLUMN labOrderId TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_procedureId` ON `expenses` (`procedureId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_labOrderId` ON `expenses` (`labOrderId`)")
            }
        }

        val MIGRATION_107_108 = object : Migration(107, 108) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 107->108: Adding procedureId to lab_orders table")
                db.execSQL("ALTER TABLE lab_orders ADD COLUMN procedureId TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_procedureId` ON `lab_orders` (`procedureId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_clinicId` ON `lab_orders` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_lab_orders_patientId` ON `lab_orders` (`patientId`)")
            }
        }

        val MIGRATION_106_107 = object : Migration(106, 107) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 106->107: Adding arrivedAt to appointments table")
                db.execSQL("ALTER TABLE appointments ADD COLUMN arrivedAt INTEGER DEFAULT NULL")
            }
        }

        val MIGRATION_105_106 = object : Migration(105, 106) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 105->106: Creating treatment_cases, treatment_recommendations tables, and adding caseId to tooth_records")
                
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `treatment_cases` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `toothNumber` INTEGER DEFAULT NULL,
                        `targetTeethJson` TEXT DEFAULT NULL,
                        `procedureType` TEXT NOT NULL,
                        `recommendationId` TEXT DEFAULT NULL,
                        `status` TEXT NOT NULL,
                        `startedAt` INTEGER NOT NULL,
                        `completedAt` INTEGER DEFAULT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL DEFAULT 0,
                        `deletedAt` INTEGER DEFAULT NULL,
                        `deletedBy` TEXT DEFAULT NULL,
                        `version` INTEGER NOT NULL DEFAULT 1,
                        `logicalClock` INTEGER NOT NULL DEFAULT 0,
                        `replaySequence` INTEGER NOT NULL DEFAULT 0,
                        `sourceDeviceId` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_cases_clinicId` ON `treatment_cases` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_cases_patientId` ON `treatment_cases` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_cases_status` ON `treatment_cases` (`status`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `treatment_recommendations` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `toothNumber` INTEGER DEFAULT NULL,
                        `targetTeethJson` TEXT DEFAULT NULL,
                        `procedureType` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `notes` TEXT NOT NULL DEFAULT '',
                        `recommendedAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `isDeleted` INTEGER NOT NULL DEFAULT 0,
                        `deletedAt` INTEGER DEFAULT NULL,
                        `deletedBy` TEXT DEFAULT NULL,
                        `version` INTEGER NOT NULL DEFAULT 1,
                        `logicalClock` INTEGER NOT NULL DEFAULT 0,
                        `replaySequence` INTEGER NOT NULL DEFAULT 0,
                        `sourceDeviceId` TEXT NOT NULL DEFAULT '',
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_recommendations_clinicId` ON `treatment_recommendations` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_recommendations_patientId` ON `treatment_recommendations` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_recommendations_status` ON `treatment_recommendations` (`status`)")

                db.execSQL("ALTER TABLE `tooth_records` ADD COLUMN `caseId` TEXT DEFAULT NULL")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tooth_records_caseId` ON `tooth_records` (`caseId`)")
            }
        }
        val MIGRATION_104_105 = object : Migration(104, 105) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 104->105: Adding uid to pending_pushes and clinicId to tooth_records")
                
                // 1. Migrate pending_pushes table to add uid column
                db.execSQL("CREATE TABLE IF NOT EXISTS `pending_pushes_new` (`id` TEXT NOT NULL, `uid` TEXT NOT NULL DEFAULT '', `collection` TEXT NOT NULL, `documentId` TEXT NOT NULL, `dataJson` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `retryCount` INTEGER NOT NULL, `lastAttemptAt` INTEGER NOT NULL, `isDelete` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("INSERT INTO `pending_pushes_new` (`id`, `uid`, `collection`, `documentId`, `dataJson`, `clinicId`, `createdAt`, `retryCount`, `lastAttemptAt`, `isDelete`) SELECT `id`, '', `collection`, `documentId`, `dataJson`, `clinicId`, `createdAt`, `retryCount`, `lastAttemptAt`, `isDelete` FROM `pending_pushes`")
                db.execSQL("DROP TABLE `pending_pushes`")
                db.execSQL("ALTER TABLE `pending_pushes_new` RENAME TO `pending_pushes`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_pending_pushes_collection_documentId` ON `pending_pushes` (`collection`, `documentId`)")

                // 2. Add clinicId column to tooth_records and backfill from parent visits
                db.execSQL("ALTER TABLE tooth_records ADD COLUMN clinicId TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE tooth_records SET clinicId = COALESCE((SELECT visits.clinicId FROM visits WHERE visits.id = tooth_records.visitId AND visits.clinicId != ''), '')")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tooth_records_clinicId` ON `tooth_records` (`clinicId`)")

                // 3. Log anomalies for orphan records (where clinicId remains empty)
                db.execSQL("""
                    INSERT INTO migration_anomaly_logs (id, legacyRecordId, sourceField, sourceValue, anomalyType, message, timestamp)
                    SELECT 'MIG_105_' || id, id, 'visitId', visitId, 'ORPHAN_TOOTH_RECORD', 'ToothRecord has no parent visit or clinicId could not be backfilled', strftime('%s','now')*1000
                    FROM tooth_records WHERE clinicId = ''
                """)
            }
        }

        val MIGRATION_103_104 = object : Migration(103, 104) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 103->104: Adding clinicId to audit_logs table")
                db.execSQL("CREATE TABLE IF NOT EXISTS `audit_logs_new` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `doctorId` TEXT NOT NULL, `doctorName` TEXT NOT NULL, `patientId` TEXT, `action` TEXT NOT NULL, `entityType` TEXT NOT NULL, `entityId` TEXT NOT NULL, `oldValue` TEXT, `newValue` TEXT, `timestamp` INTEGER NOT NULL, `deviceName` TEXT NOT NULL, `version` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                db.execSQL("INSERT INTO `audit_logs_new` (`id`, `clinicId`, `doctorId`, `doctorName`, `patientId`, `action`, `entityType`, `entityId`, `oldValue`, `newValue`, `timestamp`, `deviceName`, `version`) SELECT `id`, COALESCE((SELECT patients.clinicId FROM patients WHERE patients.id = audit_logs.patientId), ''), `doctorId`, `doctorName`, `patientId`, `action`, `entityType`, `entityId`, `oldValue`, `newValue`, `timestamp`, `deviceName`, `version` FROM `audit_logs`")
                db.execSQL("DROP TABLE `audit_logs`")
                db.execSQL("ALTER TABLE `audit_logs_new` RENAME TO `audit_logs`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_clinicId` ON `audit_logs` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_patientId` ON `audit_logs` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_logs_doctorId` ON `audit_logs` (`doctorId`)")
            }
        }

        val MIGRATION_102_103 = object : Migration(102, 103) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 102->103: Adding clinicId to medical_reports table")
                db.execSQL("CREATE TABLE IF NOT EXISTS `medical_reports_new` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `date` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `lastModifiedBy` TEXT NOT NULL, `generation` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deletedAt` INTEGER, `deletedBy` TEXT, `replaySequence` INTEGER NOT NULL, `ingestionSequence` INTEGER NOT NULL, `logicalClock` INTEGER NOT NULL, `sourceDeviceId` TEXT NOT NULL, `sourceLegacyId` TEXT, `reconstructionBatchId` TEXT, `reconstructedAt` INTEGER, PRIMARY KEY(`id`))")
                db.execSQL("INSERT INTO `medical_reports_new` (`id`, `clinicId`, `patientId`, `title`, `content`, `date`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt`) SELECT `id`, COALESCE((SELECT patients.clinicId FROM patients WHERE patients.id = medical_reports.patientId), ''), `patientId`, `title`, `content`, `date`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt` FROM `medical_reports`")
                db.execSQL("DROP TABLE `medical_reports`")
                db.execSQL("ALTER TABLE `medical_reports_new` RENAME TO `medical_reports`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_medical_reports_clinicId` ON `medical_reports` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_medical_reports_patientId` ON `medical_reports` (`patientId`)")
            }
        }

        val MIGRATION_101_102 = object : Migration(101, 102) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 101->102: Fixing migration_quarantine_entities table for current DB schema version")
                db.execSQL("DROP TABLE IF EXISTS `migration_quarantine_entities_broken`")
                db.execSQL("ALTER TABLE `migration_quarantine_entities` RENAME TO `migration_quarantine_entities_broken`")
                db.execSQL("""
                    CREATE TABLE `migration_quarantine_entities` (
                        `id` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `recordJson` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                try {
                    db.execSQL("""
                        INSERT OR IGNORE INTO `migration_quarantine_entities` (`id`, `entityType`, `reason`, `recordJson`, `timestamp`)
                        SELECT 
                            COALESCE(id, ''), 
                            COALESCE(entityType, ''), 
                            COALESCE(reason, ''), 
                            COALESCE(recordJson, ''), 
                            COALESCE(timestamp, 0)
                        FROM `migration_quarantine_entities_broken`
                    """)
                } catch (e: Exception) {
                    Log.w("AppDatabase", "Could not copy from broken quarantine table: ${e.message}")
                }
                db.execSQL("DROP TABLE IF EXISTS `migration_quarantine_entities_broken`")
            }
        }

        val MIGRATION_100_101 = object : Migration(100, 101) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 100->101: Adding clinicId to appointments, expenses, and media tables")

                // 1. appointments
                db.execSQL("CREATE TABLE IF NOT EXISTS `appointments_new` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `patientName` TEXT NOT NULL, `date` INTEGER NOT NULL, `nextStep` TEXT NOT NULL, `notes` TEXT NOT NULL, `contactStatus` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `completed` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `lastModifiedBy` TEXT NOT NULL, `generation` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deletedAt` INTEGER, `deletedBy` TEXT, `replaySequence` INTEGER NOT NULL, `ingestionSequence` INTEGER NOT NULL, `logicalClock` INTEGER NOT NULL, `sourceDeviceId` TEXT NOT NULL, `sourceLegacyId` TEXT, `reconstructionBatchId` TEXT, `reconstructedAt` INTEGER, PRIMARY KEY(`id`))")
                db.execSQL("INSERT INTO `appointments_new` (`id`, `clinicId`, `patientId`, `patientName`, `date`, `nextStep`, `notes`, `contactStatus`, `isCompleted`, `completed`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt`) SELECT `id`, COALESCE((SELECT patients.clinicId FROM patients WHERE patients.id = appointments.patientId), 'DEFAULT_CLINIC'), `patientId`, `patientName`, `date`, `nextStep`, `notes`, `contactStatus`, `isCompleted`, `completed`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt` FROM `appointments`")
                db.execSQL("DROP TABLE `appointments`")
                db.execSQL("ALTER TABLE `appointments_new` RENAME TO `appointments`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_clinicId` ON `appointments` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_patientId` ON `appointments` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_date` ON `appointments` (`date`)")

                // 2. expenses
                db.execSQL("CREATE TABLE IF NOT EXISTS `expenses_new` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `amount` REAL NOT NULL, `category` TEXT NOT NULL, `description` TEXT NOT NULL, `date` INTEGER NOT NULL, `doctorId` TEXT NOT NULL, `doctorName` TEXT NOT NULL, `syncStatus` TEXT NOT NULL, `lastModifiedBy` TEXT NOT NULL, `generation` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deletedAt` INTEGER, `deletedBy` TEXT, `replaySequence` INTEGER NOT NULL, `ingestionSequence` INTEGER NOT NULL, `logicalClock` INTEGER NOT NULL, `sourceDeviceId` TEXT NOT NULL, `sourceLegacyId` TEXT, `reconstructionBatchId` TEXT, `reconstructedAt` INTEGER, PRIMARY KEY(`id`))")
                db.execSQL("INSERT INTO `expenses_new` (`id`, `clinicId`, `amount`, `category`, `description`, `date`, `doctorId`, `doctorName`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt`) SELECT `id`, 'DEFAULT_CLINIC', `amount`, `category`, `description`, `date`, `doctorId`, `doctorName`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt` FROM `expenses`")
                db.execSQL("DROP TABLE `expenses`")
                db.execSQL("ALTER TABLE `expenses_new` RENAME TO `expenses`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_clinicId` ON `expenses` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_expenses_date` ON `expenses` (`date`)")

                // 3. media
                db.execSQL("CREATE TABLE IF NOT EXISTS `media_new` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `visitId` TEXT NOT NULL, `fileName` TEXT NOT NULL, `toothNumber` INTEGER, `category` TEXT NOT NULL, `thumbnailUrl` TEXT, `isXRay` INTEGER NOT NULL, `annotationsJson` TEXT, `createdAt` INTEGER NOT NULL, `syncStatus` TEXT NOT NULL, `lastModifiedBy` TEXT NOT NULL, `generation` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `version` INTEGER NOT NULL, `isDeleted` INTEGER NOT NULL, `deletedAt` INTEGER, `deletedBy` TEXT, `replaySequence` INTEGER NOT NULL, `ingestionSequence` INTEGER NOT NULL, `logicalClock` INTEGER NOT NULL, `sourceDeviceId` TEXT NOT NULL, `sourceLegacyId` TEXT, `reconstructionBatchId` TEXT, `reconstructedAt` INTEGER, PRIMARY KEY(`id`))")
                db.execSQL("INSERT INTO `media_new` (`id`, `clinicId`, `visitId`, `fileName`, `toothNumber`, `category`, `thumbnailUrl`, `isXRay`, `annotationsJson`, `createdAt`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt`) SELECT `id`, COALESCE((SELECT visits.clinicId FROM visits WHERE visits.id = media.visitId), 'DEFAULT_CLINIC'), `visitId`, `fileName`, `toothNumber`, `category`, `thumbnailUrl`, `isXRay`, `annotationsJson`, `createdAt`, `syncStatus`, `lastModifiedBy`, `generation`, `updatedAt`, `version`, `isDeleted`, `deletedAt`, `deletedBy`, `replaySequence`, `ingestionSequence`, `logicalClock`, `sourceDeviceId`, `sourceLegacyId`, `reconstructionBatchId`, `reconstructedAt` FROM `media`")
                db.execSQL("DROP TABLE `media`")
                db.execSQL("ALTER TABLE `media_new` RENAME TO `media`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_clinicId` ON `media` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_media_visitId` ON `media` (`visitId`)")
            }
        }

        val MIGRATION_99_100 = object : Migration(99, 100) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 99->100: Adding clinicId to canonical tables with proper ownership and indexes")

                // 1. canonical_clinical_procedures
                db.execSQL("ALTER TABLE canonical_clinical_procedures ADD COLUMN clinicId TEXT NOT NULL DEFAULT 'DEFAULT_CLINIC'")
                db.execSQL("UPDATE canonical_clinical_procedures SET clinicId = COALESCE((SELECT visits.clinicId FROM visits WHERE visits.id = canonical_clinical_procedures.legacyVisitId), 'DEFAULT_CLINIC')")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_clinical_procedures_clinicId` ON `canonical_clinical_procedures` (`clinicId`)")

                // 2. canonical_treatment_sessions
                db.execSQL("ALTER TABLE canonical_treatment_sessions ADD COLUMN clinicId TEXT NOT NULL DEFAULT 'DEFAULT_CLINIC'")
                db.execSQL("UPDATE canonical_treatment_sessions SET clinicId = COALESCE((SELECT canonical_clinical_procedures.clinicId FROM canonical_clinical_procedures WHERE canonical_clinical_procedures.id = canonical_treatment_sessions.procedureId), 'DEFAULT_CLINIC')")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_treatment_sessions_clinicId` ON `canonical_treatment_sessions` (`clinicId`)")

                // 3. canonical_clinical_findings
                db.execSQL("ALTER TABLE canonical_clinical_findings ADD COLUMN clinicId TEXT NOT NULL DEFAULT 'DEFAULT_CLINIC'")
                db.execSQL("UPDATE canonical_clinical_findings SET clinicId = COALESCE((SELECT patients.clinicId FROM patients WHERE patients.id = canonical_clinical_findings.patientId), 'DEFAULT_CLINIC')")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_clinical_findings_clinicId` ON `canonical_clinical_findings` (`clinicId`)")

                // 4. canonical_tooth_states
                db.execSQL("ALTER TABLE canonical_tooth_states ADD COLUMN clinicId TEXT NOT NULL DEFAULT 'DEFAULT_CLINIC'")
                db.execSQL("UPDATE canonical_tooth_states SET clinicId = COALESCE((SELECT patients.clinicId FROM patients WHERE patients.id = canonical_tooth_states.patientId), 'DEFAULT_CLINIC')")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_tooth_states_clinicId` ON `canonical_tooth_states` (`clinicId`)")

                // 5. canonical_administrative_artifacts
                db.execSQL("ALTER TABLE canonical_administrative_artifacts ADD COLUMN clinicId TEXT NOT NULL DEFAULT 'DEFAULT_CLINIC'")
                db.execSQL("UPDATE canonical_administrative_artifacts SET clinicId = COALESCE((SELECT patients.clinicId FROM patients WHERE patients.id = canonical_administrative_artifacts.patientId), 'DEFAULT_CLINIC')")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_administrative_artifacts_clinicId` ON `canonical_administrative_artifacts` (`clinicId`)")
            }
        }

        val MIGRATION_98_99 = object : Migration(98, 99) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 98->99: Creating sync_intents_v2 table")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `sync_intents_v2` (
                        `id` TEXT NOT NULL,
                        `clinicId` TEXT NOT NULL,
                        `collection` TEXT NOT NULL,
                        `documentId` TEXT NOT NULL,
                        `isDelete` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `attempts` INTEGER NOT NULL,
                        `lastAttemptTimestamp` INTEGER NOT NULL,
                        `errorMessage` TEXT,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_intents_v2_status` ON `sync_intents_v2` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_intents_v2_clinicId` ON `sync_intents_v2` (`clinicId`)")
            }
        }

        val MIGRATION_97_98 = object : Migration(97, 98) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 97->98: Creating canonical clinical persistence tables and updating pending_pushes")
                
                // Add isDelete column to pending_pushes to support transactional outbox delete semantics
                // Check if column exists first to avoid duplicate column name error
                val cursor = db.query("PRAGMA table_info(pending_pushes)")
                var exists = false
                while (cursor.moveToNext()) {
                    val nameIndex = cursor.getColumnIndex("name")
                    if (nameIndex != -1 && cursor.getString(nameIndex) == "isDelete") {
                        exists = true
                        break
                    }
                }
                cursor.close()
                if (!exists) {
                    db.execSQL("ALTER TABLE pending_pushes ADD COLUMN isDelete INTEGER NOT NULL DEFAULT 0")
                }

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_clinical_procedures` (
                        `id` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `procedureType` TEXT NOT NULL,
                        `specialty` TEXT NOT NULL,
                        `lifecycle` TEXT NOT NULL,
                        `sitesJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `legacyVisitId` TEXT,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_clinical_procedures_patientId` ON `canonical_clinical_procedures` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_clinical_procedures_procedureType` ON `canonical_clinical_procedures` (`procedureType`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_treatment_sessions` (
                        `id` TEXT NOT NULL,
                        `procedureId` TEXT NOT NULL,
                        `sequence` INTEGER NOT NULL,
                        `purpose` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `payloadJson` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`procedureId`) REFERENCES `canonical_clinical_procedures`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_treatment_sessions_procedureId` ON `canonical_treatment_sessions` (`procedureId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_clinical_findings` (
                        `id` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `siteJson` TEXT NOT NULL,
                        `findingType` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_clinical_findings_patientId` ON `canonical_clinical_findings` (`patientId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_tooth_states` (
                        `id` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `toothNumber` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_tooth_states_patientId` ON `canonical_tooth_states` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_tooth_states_toothNumber` ON `canonical_tooth_states` (`toothNumber`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canonical_administrative_artifacts` (
                        `id` TEXT NOT NULL,
                        `patientId` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canonical_administrative_artifacts_patientId` ON `canonical_administrative_artifacts` (`patientId`)")
            }
        }

        val MIGRATION_96_97 = object : Migration(96, 97) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 96->97: Creating clinical migration and normalization tables")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `clinical_procedures` (
                        `id` TEXT NOT NULL,
                        `visitId` TEXT NOT NULL,
                        `toothNumber` INTEGER NOT NULL,
                        `procedureType` TEXT NOT NULL,
                        `lifecycle` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`visitId`) REFERENCES `visits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_clinical_procedures_visitId` ON `clinical_procedures` (`visitId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `treatment_sessions` (
                        `id` TEXT NOT NULL,
                        `procedureId` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`procedureId`) REFERENCES `clinical_procedures`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_treatment_sessions_procedureId` ON `treatment_sessions` (`procedureId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `canals` (
                        `id` TEXT NOT NULL,
                        `sessionId` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `workingLengthMm` TEXT,
                        `obturated` INTEGER NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`sessionId`) REFERENCES `treatment_sessions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_canals_sessionId` ON `canals` (`sessionId`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `migration_anomaly_logs` (
                        `id` TEXT NOT NULL,
                        `legacyRecordId` TEXT NOT NULL,
                        `sourceField` TEXT NOT NULL,
                        `sourceValue` TEXT NOT NULL,
                        `anomalyType` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)

                // Safely repair or create migration_quarantine_entities table with the exact required 5 columns
                db.execSQL("DROP TABLE IF EXISTS `migration_quarantine_entities_broken`")
                db.execSQL("ALTER TABLE `migration_quarantine_entities` RENAME TO `migration_quarantine_entities_broken`")

                db.execSQL("""
                    CREATE TABLE `migration_quarantine_entities` (
                        `id` TEXT NOT NULL,
                        `entityType` TEXT NOT NULL,
                        `recordJson` TEXT NOT NULL,
                        `reason` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """)

                // Try to copy compatible data if columns existed in the broken table
                try {
                    db.execSQL("""
                        INSERT OR IGNORE INTO `migration_quarantine_entities` (`id`, `entityType`, `recordJson`, `reason`, `timestamp`)
                        SELECT 
                            COALESCE(id, ''), 
                            COALESCE(entityType, ''), 
                            COALESCE(recordJson, ''), 
                            COALESCE(reason, ''), 
                            COALESCE(timestamp, 0)
                        FROM `migration_quarantine_entities_broken`
                    """)
                } catch (e: Exception) {
                    Log.w("AppDatabase", "Could not copy data from broken migration_quarantine_entities table: ${e.message}")
                }

                db.execSQL("DROP TABLE IF EXISTS `migration_quarantine_entities_broken`")
            }
        }

        val MIGRATION_95_96 = object : Migration(95, 96) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE lab_orders ADD COLUMN clinicId TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_94_95 = object : Migration(94, 95) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tooth_records ADD COLUMN groupId TEXT")
                db.execSQL("ALTER TABLE visits ADD COLUMN groupId TEXT")
            }
        }

        val MIGRATION_93_94 = object : Migration(93, 94) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 93->94: Dropping dead clinical event sourcing tables")
                db.execSQL("DROP TABLE IF EXISTS treatment_objectives")
                db.execSQL("DROP TABLE IF EXISTS clinical_events")
                db.execSQL("DROP TABLE IF EXISTS tooth_projections")
                db.execSQL("DROP TABLE IF EXISTS clinical_context_projections")
                db.execSQL("DROP TABLE IF EXISTS recovery_journal")
                db.execSQL("DROP TABLE IF EXISTS replay_checkpoints")
                db.execSQL("DROP TABLE IF EXISTS system_sequences")
            }
        }

        val MIGRATION_92_93 = object : Migration(92, 93) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 92->93: Dropping legacy transactions table")
                db.execSQL("DROP TABLE IF EXISTS transactions")
            }
        }

        val MIGRATION_91_92 = object : Migration(91, 92) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 91->92: Unifying Ledger - Removing WALLET types")
                
                // 1. Convert WALLET_IN to PAYMENT with CASH source (representing income entering the clinic)
                db.execSQL("UPDATE ledger_entries SET type = 'PAYMENT', source = 'CASH' WHERE type = 'WALLET_IN'")

                // 2. Convert WALLET_OUT to PAYMENT with WALLET source (representing credit being consumed)
                db.execSQL("UPDATE ledger_entries SET type = 'PAYMENT', source = 'WALLET' WHERE type = 'WALLET_OUT'")
            }
        }

        val MIGRATION_90_91 = object : Migration(90, 91) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 90->91: no-op")
            }
        }

        val MIGRATION_89_90 = object : Migration(89, 90) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 89->90: Preserving Payment Source")
                
                // 1. Add source column to ledger_entries
                db.execSQL("ALTER TABLE ledger_entries ADD COLUMN source TEXT NOT NULL DEFAULT 'CASH'")

                // 2. Backfill source for wallet transactions
                db.execSQL("UPDATE ledger_entries SET source = 'WALLET' WHERE type IN ('WALLET_IN', 'WALLET_OUT')")
            }
        }

        val MIGRATION_88_89 = object : Migration(88, 89) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 88->89: Clean Ledger Rebuild")

                // 1. Create clean ledger_entries table
                db.execSQL("DROP TABLE IF EXISTS ledger_entries_new")
                db.execSQL("""
                    CREATE TABLE ledger_entries_new (
                        id TEXT PRIMARY KEY NOT NULL,
                        clinicId TEXT NOT NULL DEFAULT '',
                        patientId TEXT NOT NULL DEFAULT '',
                        visitId TEXT,
                        recordId TEXT,
                        type TEXT NOT NULL,
                        amount REAL NOT NULL DEFAULT 0.0,
                        note TEXT NOT NULL DEFAULT '',
                        date INTEGER NOT NULL DEFAULT 0,
                        doctorId TEXT NOT NULL DEFAULT '',
                        doctorShare REAL NOT NULL DEFAULT 0.0,
                        labFee REAL NOT NULL DEFAULT 0.0,
                        isDeleted INTEGER NOT NULL DEFAULT 0,
                        deletedAt INTEGER,
                        updatedAt INTEGER NOT NULL DEFAULT 0,
                        version INTEGER NOT NULL DEFAULT 1,
                        deviceId TEXT NOT NULL DEFAULT ''
                    )
                """)

                // 2. Migrate tooth_records → CHARGE entries
                db.execSQL("""
                    INSERT OR IGNORE INTO ledger_entries_new
                        (id, clinicId, patientId, visitId, recordId, type, amount, note,
                         date, doctorId, doctorShare, isDeleted, updatedAt, version)
                    SELECT
                        'CHG_' || id, COALESCE(clinicId,''), patientId, visitId, id,
                        'CHARGE',
                        MAX(0.0, cost),
                        'Procedure charge',
                        CASE WHEN creationTimestamp > 0 THEN creationTimestamp ELSE updatedAt END,
                        COALESCE(doctorId,''), COALESCE(doctorShareAmount,0.0),
                        isDeleted, updatedAt, 1
                    FROM tooth_records
                    WHERE cost > 0.0
                      AND status NOT IN ('PROPOSED','EXISTING','EXISTING_RESTORATION','EXISTING_PROSTHODONTICS')
                """)

                // 3. Migrate tooth_records discounts → DISCOUNT entries
                db.execSQL("""
                    INSERT OR IGNORE INTO ledger_entries_new
                        (id, clinicId, patientId, visitId, recordId, type, amount, note,
                         date, doctorId, isDeleted, updatedAt, version)
                    SELECT
                        'DSC_' || id, COALESCE(clinicId,''), patientId, visitId, id,
                        'DISCOUNT', discount, 'Procedure discount',
                        CASE WHEN creationTimestamp > 0 THEN creationTimestamp ELSE updatedAt END,
                        COALESCE(doctorId,''), isDeleted, updatedAt, 1
                    FROM tooth_records
                    WHERE discount > 0.0
                """)

                // 4. Migrate transactions → PAYMENT / DISCOUNT / REFUND / WALLET entries
                db.execSQL("""
                    INSERT OR IGNORE INTO ledger_entries_new
                        (id, clinicId, patientId, visitId, type, amount, note,
                         date, doctorId, doctorShare, labFee, isDeleted, updatedAt, version)
                    SELECT
                        'PAY_' || id, COALESCE(clinicId,''), patientId, visitId,
                        CASE type
                            WHEN 'PAYMENT'          THEN 'PAYMENT'
                            WHEN 'DISCOUNT'         THEN 'DISCOUNT'
                            WHEN 'REFUND'           THEN 'REFUND'
                            WHEN 'WALLET_DEPOSIT'   THEN 'WALLET_IN'
                            WHEN 'WALLET_WITHDRAWAL' THEN 'WALLET_OUT'
                            ELSE 'PAYMENT'
                        END,
                        amount,
                        COALESCE(description,'Payment'),
                        CASE WHEN timestamp > 0 THEN timestamp ELSE updatedAt END,
                        COALESCE(doctorId,''),
                        COALESCE(doctorShareAmount,0.0),
                        COALESCE(labFee,0.0),
                        isDeleted, updatedAt, 1
                    FROM transactions
                    WHERE amount > 0.0
                """)

                // 5. Migrate transaction.discount → separate DISCOUNT entries
                db.execSQL("""
                    INSERT OR IGNORE INTO ledger_entries_new
                        (id, clinicId, patientId, visitId, type, amount, note,
                         date, doctorId, isDeleted, updatedAt, version)
                    SELECT
                        'DSC_PAY_' || id, COALESCE(clinicId,''), patientId, visitId,
                        'DISCOUNT', discount, 'Payment discount',
                        CASE WHEN timestamp > 0 THEN timestamp ELSE updatedAt END,
                        COALESCE(doctorId,''), isDeleted, updatedAt, 1
                    FROM transactions
                    WHERE discount > 0.0
                """)

                // 6. Replace old table
                db.execSQL("DROP TABLE IF EXISTS ledger_entries")
                db.execSQL("ALTER TABLE ledger_entries_new RENAME TO ledger_entries")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_patient ON ledger_entries(patientId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_clinic  ON ledger_entries(clinicId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_record  ON ledger_entries(recordId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_ledger_visit   ON ledger_entries(visitId)")

                // 7. Drop all obsolete tables
                val obsolete = listOf(
                    "financial_allocations", "patient_financial_projections",
                    "objectives", "clinical_events", "clinical_context_projections",
                    "tooth_state_projections", "processed_remote_events"
                )
                obsolete.forEach { db.execSQL("DROP TABLE IF EXISTS $it") }
            }
        }

        val MIGRATION_87_88 = object : Migration(87, 88) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "RUNTIME_VERIFY: Starting Migration 87->88: Schema Hardening")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS clinic_policies_new (
                        clinicId TEXT PRIMARY KEY NOT NULL,
                        configJson TEXT NOT NULL DEFAULT '{}',
                        updatedAt INTEGER NOT NULL DEFAULT 0
                    )
                """)
                db.execSQL("""
                    INSERT OR IGNORE INTO clinic_policies_new (clinicId, configJson, updatedAt)
                    SELECT clinicId,
                           COALESCE(configJson, config, '{}'),
                           COALESCE(updatedAt, 0)
                    FROM clinic_policies
                """)
                db.execSQL("DROP TABLE IF EXISTS clinic_policies")
                db.execSQL("ALTER TABLE clinic_policies_new RENAME TO clinic_policies")

                db.execSQL("ALTER TABLE visits ADD COLUMN clinicId TEXT NOT NULL DEFAULT 'QUARANTINE_CLINIC'")
                db.execSQL("""
                    UPDATE visits SET clinicId = (
                        SELECT clinicId FROM patients WHERE patients.id = visits.patientId
                    ) WHERE clinicId = 'QUARANTINE_CLINIC' AND patientId IN (SELECT id FROM patients WHERE clinicId != '')
                """)

                db.execSQL("ALTER TABLE ledger_entries ADD COLUMN clinicId TEXT NOT NULL DEFAULT 'QUARANTINE_CLINIC'")
                db.execSQL("""
                    UPDATE ledger_entries SET clinicId = (
                        SELECT clinicId FROM patients WHERE patients.id = ledger_entries.patientId
                    ) WHERE clinicId = 'QUARANTINE_CLINIC' AND patientId IN (SELECT id FROM patients WHERE clinicId != '')
                """)
            }
        }

        val MIGRATION_1_36 = object : Migration(1, 36) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_36_37 = object : Migration(36, 37) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_37_38 = object : Migration(37, 38) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_38_39 = object : Migration(38, 39) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_39_40 = object : Migration(39, 40) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_40_41 = object : Migration(40, 41) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_41_42 = object : Migration(41, 42) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_42_43 = object : Migration(42, 43) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_43_44 = object : Migration(43, 44) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_44_45 = object : Migration(44, 45) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_45_46 = object : Migration(45, 46) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_46_47 = object : Migration(46, 47) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_47_48 = object : Migration(47, 48) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_48_49 = object : Migration(48, 49) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_49_50 = object : Migration(49, 50) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_50_51 = object : Migration(50, 51) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_51_52 = object : Migration(51, 52) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_52_53 = object : Migration(52, 53) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_53_54 = object : Migration(53, 54) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_54_55 = object : Migration(54, 55) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_55_56 = object : Migration(55, 56) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_56_57 = object : Migration(56, 57) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_57_58 = object : Migration(57, 58) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_58_59 = object : Migration(58, 59) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_59_60 = object : Migration(59, 60) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_60_61 = object : Migration(60, 61) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_61_62 = object : Migration(61, 62) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_62_63 = object : Migration(62, 63) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_63_64 = object : Migration(63, 64) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_64_65 = object : Migration(64, 65) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_65_66 = object : Migration(65, 66) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_66_67 = object : Migration(66, 67) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_67_68 = object : Migration(67, 68) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_68_69 = object : Migration(68, 69) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_69_70 = object : Migration(69, 70) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_70_71 = object : Migration(70, 71) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_71_72 = object : Migration(71, 72) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_72_73 = object : Migration(72, 73) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_73_74 = object : Migration(73, 74) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_74_75 = object : Migration(74, 75) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_75_76 = object : Migration(75, 76) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_76_77 = object : Migration(76, 77) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_77_78 = object : Migration(77, 78) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_78_79 = object : Migration(78, 79) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_79_80 = object : Migration(79, 80) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_80_81 = object : Migration(80, 81) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_81_82 = object : Migration(81, 82) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_82_83 = object : Migration(82, 83) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_83_84 = object : Migration(83, 84) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_84_85 = object : Migration(84, 85) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_85_86 = object : Migration(85, 86) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_86_87 = object : Migration(86, 87) { override fun migrate(db: SupportSQLiteDatabase) {} }
        val MIGRATION_70_74 = object : Migration(70, 74) { override fun migrate(db: SupportSQLiteDatabase) {} }

        val MIGRATION_133_134 = object : Migration(133, 134) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 133->134: Ensure clinic_settings table and patient_allergies columns")
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `clinic_settings` (
                        `clinicId` TEXT NOT NULL,
                        `clinicName` TEXT NOT NULL,
                        `logoImageUri` TEXT,
                        `address` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `specialtyTitle` TEXT NOT NULL,
                        `taxRegistrationId` TEXT,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`clinicId`)
                    )
                """)

                val existingCols = mutableSetOf<String>()
                db.query("PRAGMA table_info(`patient_allergies`)").use { c ->
                    val nameIdx = c.getColumnIndex("name")
                    while (c.moveToNext()) {
                        existingCols.add(c.getString(nameIdx))
                    }
                }

                var revisionIdAdded = false
                if (!existingCols.contains("revisionId")) {
                    db.execSQL("ALTER TABLE `patient_allergies` ADD COLUMN `revisionId` TEXT NOT NULL DEFAULT ''")
                    revisionIdAdded = true
                }
                if (!existingCols.contains("parentRevisionId")) {
                    db.execSQL("ALTER TABLE `patient_allergies` ADD COLUMN `parentRevisionId` TEXT")
                }
                if (!existingCols.contains("sourceDeviceId")) {
                    db.execSQL("ALTER TABLE `patient_allergies` ADD COLUMN `sourceDeviceId` TEXT NOT NULL DEFAULT ''")
                }

                if (revisionIdAdded) {
                    db.execSQL("UPDATE `patient_allergies` SET `revisionId` = 'legacy-' || `id`")
                }

                db.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_clinicId` ON `patient_allergies` (`clinicId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_patientId` ON `patient_allergies` (`patientId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_verificationState` ON `patient_allergies` (`verificationState`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_patient_allergies_lifecycleState` ON `patient_allergies` (`lifecycleState`)")
            }
        }

        val MIGRATION_134_135 = object : Migration(134, 135) {
            override fun migrate(db: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 134->135: Add whole-piastre Long money columns")

                val tablesAndColumns = listOf(
                    Triple("ledger_entries", "amount", "amountPiastres"),
                    Triple("ledger_entries", "labFee", "labFeePiastres"),
                    Triple("expenses", "amount", "amountPiastres"),
                    Triple("price_list", "price", "pricePiastres"),
                    Triple("tooth_records", "cost", "costPiastres"),
                    Triple("tooth_records", "discount", "discountPiastres"),
                    Triple("tooth_records", "snapshotPrice", "snapshotPricePiastres"),
                    Triple("tooth_records", "refund", "refundPiastres"),
                    Triple("tooth_records", "totalCost", "totalCostPiastres"),
                    Triple("tooth_records", "amountPaid", "amountPaidPiastres"),
                    Triple("lab_orders", "cost", "costPiastres")
                )

                for ((table, oldCol, newCol) in tablesAndColumns) {
                    val existingCols = mutableSetOf<String>()
                    db.query("PRAGMA table_info(`$table`)").use { c ->
                        val nameIdx = c.getColumnIndex("name")
                        while (c.moveToNext()) {
                            existingCols.add(c.getString(nameIdx))
                        }
                    }

                    if (existingCols.contains(newCol)) {
                        Log.w("F6c", "Column $table.$newCol already existed, skipping backfill")
                        continue
                    }

                    if (table == "lab_orders" && oldCol == "cost") {
                        db.execSQL("ALTER TABLE `$table` ADD COLUMN `$newCol` INTEGER")
                    } else {
                        db.execSQL("ALTER TABLE `$table` ADD COLUMN `$newCol` INTEGER NOT NULL DEFAULT 0")
                    }

                    var mismatchCount = 0
                    val queryStr = if (table == "lab_orders" && oldCol == "cost") {
                        "SELECT `$oldCol` FROM `$table` WHERE `$oldCol` IS NOT NULL"
                    } else {
                        "SELECT `$oldCol` FROM `$table`"
                    }
                    db.query(queryStr).use { c ->
                        val colIdx = c.getColumnIndex(oldCol)
                        while (c.moveToNext()) {
                            val v = c.getDouble(colIdx)
                            val scaled = v * 100.0
                            val rounded = Math.round(scaled).toDouble()
                            if (Math.abs(scaled - rounded) > 0.000001) {
                                mismatchCount++
                            }
                        }
                    }
                    Log.w("F6c", "Column $table.$oldCol -> $newCol precision mismatch count (> 0.000001): $mismatchCount")

                    if (table == "lab_orders" && oldCol == "cost") {
                        db.execSQL("UPDATE `$table` SET `$newCol` = CAST(ROUND(`$oldCol` * 100) AS INTEGER) WHERE `$oldCol` IS NOT NULL")
                    } else {
                        db.execSQL("UPDATE `$table` SET `$newCol` = CAST(ROUND(`$oldCol` * 100) AS INTEGER)")
                    }
                }
            }
        }

        val MIGRATION_137_138 = object : Migration(137, 138) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 137->138: Add clinic_diagnosis_catalog, tooth_diagnoses, diagnosis_procedure_links tables")
                database.execSQL("CREATE TABLE IF NOT EXISTS `clinic_diagnosis_catalog` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `name` TEXT NOT NULL, `category` TEXT NOT NULL, `usageCount` INTEGER NOT NULL, `isSeeded` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_clinic_diagnosis_catalog_clinicId` ON `clinic_diagnosis_catalog` (`clinicId`)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_clinic_diagnosis_catalog_clinicId_name` ON `clinic_diagnosis_catalog` (`clinicId`, `name`)")
                
                database.execSQL("CREATE TABLE IF NOT EXISTS `tooth_diagnoses` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `patientId` TEXT NOT NULL, `toothNumber` INTEGER NOT NULL, `diagnosisName` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `notes` TEXT, `isDeleted` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_tooth_diagnoses_clinicId` ON `tooth_diagnoses` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_tooth_diagnoses_patientId` ON `tooth_diagnoses` (`patientId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_tooth_diagnoses_toothNumber` ON `tooth_diagnoses` (`toothNumber`)")

                database.execSQL("CREATE TABLE IF NOT EXISTS `diagnosis_procedure_links` (`id` TEXT NOT NULL, `clinicId` TEXT NOT NULL, `diagnosisName` TEXT NOT NULL, `procedureType` TEXT NOT NULL, `linkCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_diagnosis_procedure_links_clinicId` ON `diagnosis_procedure_links` (`clinicId`)")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_diagnosis_procedure_links_diagnosisName` ON `diagnosis_procedure_links` (`diagnosisName`)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_diagnosis_procedure_links_clinicId_diagnosisName_procedureType` ON `diagnosis_procedure_links` (`clinicId`, `diagnosisName`, `procedureType`)")
            }
        }

        val MIGRATION_138_139 = object : Migration(138, 139) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 138->139: Add seatedAt column to appointments table")
                database.execSQL("ALTER TABLE `appointments` ADD COLUMN `seatedAt` INTEGER")
            }
        }

        val MIGRATION_139_140 = object : Migration(139, 140) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 139->140: Add catalogKey column to patient_allergies, patient_conditions, patient_medications tables")
                database.execSQL("ALTER TABLE `patient_allergies` ADD COLUMN `catalogKey` TEXT")
                database.execSQL("ALTER TABLE `patient_conditions` ADD COLUMN `catalogKey` TEXT")
                database.execSQL("ALTER TABLE `patient_medications` ADD COLUMN `catalogKey` TEXT")
            }
        }

        val MIGRATION_140_141 = object : Migration(140, 141) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 140->141: Add unique index on tooth_diagnoses (clinicId, patientId, toothNumber, diagnosisName)")
                database.execSQL("DELETE FROM tooth_diagnoses WHERE rowid NOT IN (SELECT MIN(rowid) FROM tooth_diagnoses GROUP BY clinicId, patientId, toothNumber, diagnosisName)")
                database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tooth_diagnoses_clinicId_patientId_toothNumber_diagnosisName` ON `tooth_diagnoses` (`clinicId`, `patientId`, `toothNumber`, `diagnosisName`)")
            }
        }

        val MIGRATION_141_142 = object : Migration(141, 142) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 141->142: Add timestamp column to canals table")
                database.execSQL("ALTER TABLE `canals` ADD COLUMN `timestamp` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_142_143 = object : Migration(142, 143) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 142->143: Add doctorName column to clinic_settings and clear old default clinicName")
                database.execSQL("ALTER TABLE `clinic_settings` ADD COLUMN `doctorName` TEXT NOT NULL DEFAULT ''")
                database.execSQL("UPDATE `clinic_settings` SET `clinicName` = '' WHERE `clinicName` = 'A.O Clinic Dental Center'")
            }
        }

        val MIGRATION_143_144 = object : Migration(143, 144) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 143->144: Add onsetDate column to patient_allergies table")
                database.execSQL("ALTER TABLE `patient_allergies` ADD COLUMN `onsetDate` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_144_145 = object : Migration(144, 145) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 144->145: Add dateSource column to patient_conditions table")
                database.execSQL("ALTER TABLE `patient_conditions` ADD COLUMN `dateSource` TEXT")
            }
        }

        val MIGRATION_145_146 = object : Migration(145, 146) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `appointments` ADD COLUMN `durationMinutes` INTEGER NOT NULL DEFAULT 30")
                database.execSQL("ALTER TABLE `appointments` ADD COLUMN `procedureId` TEXT")
                database.execSQL("CREATE INDEX IF NOT EXISTS `index_appointments_procedureId` ON `appointments` (`procedureId`)")
            }
        }

        val MIGRATION_146_147 = object : Migration(146, 147) {
            override fun migrate(database: SupportSQLiteDatabase) {
                Log.i("AppDatabase", "MIGRATION 146->147: Add cancelReason column to appointments table")
                database.execSQL("ALTER TABLE `appointments` ADD COLUMN `cancelReason` TEXT")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(
            MIGRATION_1_36,
            MIGRATION_36_37, MIGRATION_37_38, MIGRATION_38_39, MIGRATION_39_40, MIGRATION_40_41,
            MIGRATION_41_42, MIGRATION_42_43, MIGRATION_43_44, MIGRATION_44_45, MIGRATION_45_46,
            MIGRATION_46_47, MIGRATION_47_48, MIGRATION_48_49, MIGRATION_49_50, MIGRATION_50_51,
            MIGRATION_51_52, MIGRATION_52_53, MIGRATION_53_54, MIGRATION_54_55, MIGRATION_55_56,
            MIGRATION_56_57, MIGRATION_57_58, MIGRATION_58_59, MIGRATION_59_60, MIGRATION_60_61,
            MIGRATION_61_62, MIGRATION_62_63, MIGRATION_63_64, MIGRATION_64_65, MIGRATION_65_66,
            MIGRATION_66_67, MIGRATION_67_68, MIGRATION_68_69, MIGRATION_69_70, MIGRATION_70_71,
            MIGRATION_71_72, MIGRATION_72_73, MIGRATION_73_74, MIGRATION_74_75, MIGRATION_75_76,
            MIGRATION_76_77, MIGRATION_77_78, MIGRATION_78_79, MIGRATION_79_80, MIGRATION_80_81,
            MIGRATION_81_82, MIGRATION_82_83, MIGRATION_83_84, MIGRATION_84_85, MIGRATION_85_86,
            MIGRATION_86_87, MIGRATION_87_88, MIGRATION_88_89, MIGRATION_89_90, MIGRATION_90_91,
            MIGRATION_91_92, MIGRATION_92_93, MIGRATION_93_94, MIGRATION_94_95, MIGRATION_95_96,
            MIGRATION_96_97, MIGRATION_97_98, MIGRATION_98_99, MIGRATION_99_100, MIGRATION_100_101,
            MIGRATION_101_102, MIGRATION_102_103, MIGRATION_103_104, MIGRATION_104_105, MIGRATION_105_106,
            MIGRATION_106_107, MIGRATION_107_108, MIGRATION_108_109, MIGRATION_109_110, MIGRATION_110_111,
            MIGRATION_111_112, MIGRATION_112_113, MIGRATION_113_114, MIGRATION_114_115, MIGRATION_115_116,
            MIGRATION_116_117, MIGRATION_117_118, MIGRATION_118_119, MIGRATION_119_120, MIGRATION_120_121,
            MIGRATION_121_122, MIGRATION_122_123, MIGRATION_123_124, MIGRATION_124_125, MIGRATION_125_126, MIGRATION_126_127, MIGRATION_127_128,
            MIGRATION_128_129, MIGRATION_129_130, MIGRATION_130_131, MIGRATION_131_132, MIGRATION_132_133, MIGRATION_133_134, MIGRATION_134_135, MIGRATION_135_136, MIGRATION_136_137,
            MIGRATION_137_138,
            MIGRATION_138_139,
            MIGRATION_139_140,
            MIGRATION_140_141,
            MIGRATION_141_142,
            MIGRATION_142_143,
            MIGRATION_143_144,
            MIGRATION_144_145,
            MIGRATION_145_146,
            MIGRATION_146_147,
            MIGRATION_147_148,
            MIGRATION_148_149
        )
    }
}
