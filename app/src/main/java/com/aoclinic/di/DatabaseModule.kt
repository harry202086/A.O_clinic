package com.aoclinic.di

import android.content.Context
import android.util.Log
import androidx.room.Room
import com.aoclinic.data.DatabaseKeyManager
import com.aoclinic.data.db.*
import com.aoclinic.data.repo.*
import net.sqlcipher.database.SupportFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        val vaultResolver = com.aoclinic.data.DatabaseVaultResolver(context)
        val dbName = vaultResolver.getDatabaseName()
        val targetVersion = AppDatabase::class.java.getAnnotation(androidx.room.Database::class.java)?.version ?: 133
        android.util.Log.i("DatabaseModule", "RUNTIME_VERIFY: Initializing AppDatabase '$dbName'. Target version: $targetVersion")
        DatabaseKeyManager.migrateToEncryptedDatabase(context)
        val passphrase = DatabaseKeyManager.getOrCreateKey(context)
        val factory = SupportFactory(passphrase, null, false)

        val dbFile = context.getDatabasePath(dbName)
        if (dbFile.exists()) {
            try {
                val passphraseHex = "x'" + passphrase.joinToString("") { "%02x".format(it) } + "'"
                val sqliteDb = net.sqlcipher.database.SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    passphraseHex,
                    null,
                    net.sqlcipher.database.SQLiteDatabase.OPEN_READWRITE
                )
                try {
                    sqliteDb.rawExecSQL("PRAGMA wal_checkpoint(FULL);")
                } catch (_: Exception) {}
                val currentVersion = sqliteDb.version
                sqliteDb.close()
                val decision = DatabaseGate.decide(currentVersion, AppDatabase.MIN_SUPPORTED_VERSION, targetVersion)
                when (decision) {
                    DatabaseDecision.BELOW -> {
                        val errorMsg = context.getString(com.aoclinic.R.string.db_below_baseline_error, currentVersion)
                        vaultResolver.setLastMigrationError(errorMsg)
                        Log.e("DatabaseModule", errorMsg)
                        throw IllegalStateException(errorMsg)
                    }
                    DatabaseDecision.ABOVE -> {
                        val errorMsg = context.getString(com.aoclinic.R.string.db_above_baseline_error, currentVersion)
                        vaultResolver.setLastMigrationError(errorMsg)
                        Log.e("DatabaseModule", errorMsg)
                        throw IllegalStateException(errorMsg)
                    }
                    DatabaseDecision.OK -> {}
                }
                val backupFile = java.io.File(dbFile.parentFile, "${dbFile.name}.pre-migration-$currentVersion")
                if (!backupFile.exists()) {
                    dbFile.copyTo(backupFile, overwrite = true)
                    val walFile = java.io.File(dbFile.parentFile, "${dbFile.name}-wal")
                    if (walFile.exists()) {
                        walFile.copyTo(java.io.File(dbFile.parentFile, "${backupFile.name}-wal"), overwrite = true)
                    }
                    val shmFile = java.io.File(dbFile.parentFile, "${dbFile.name}-shm")
                    if (shmFile.exists()) {
                        shmFile.copyTo(java.io.File(dbFile.parentFile, "${backupFile.name}-shm"), overwrite = true)
                    }
                    Log.i("DatabaseModule", "Backed up pre-migration database version $currentVersion to ${backupFile.name}")
                }
            } catch (e: Exception) {
                if (e is IllegalStateException) throw e
                Log.w("DatabaseModule", "Could not check pre-migration version or backup db", e)
            }
        }

        return try {
            val db = Room.databaseBuilder(
                context,
                AppDatabase::class.java,
                dbName
            )
            .openHelperFactory(factory)
            .addMigrations(*AppDatabase.ALL_MIGRATIONS)
            .build()
            db.openHelper.writableDatabase.close()
            db
        } catch (e: Exception) {
            Log.e("DatabaseModule", "FATAL: Failed to open AppDatabase '$dbName'. Refusing destructive recovery.", e)
            throw e
        }
    }

    @Provides
    @Singleton
    fun provideSystemDatabase(@ApplicationContext context: Context): SystemDatabase {
        val passphrase = DatabaseKeyManager.getOrCreateKey(context)
        val factory = SupportFactory(passphrase, null, false)

        return try {
            val db = Room.databaseBuilder(
                context,
                SystemDatabase::class.java,
                "ao_clinic_system.db"
            )
            .openHelperFactory(factory)
            .build()
            db.openHelper.writableDatabase.close()
            db
        } catch (e: Exception) {
            Log.e("DatabaseModule", "FATAL: Failed to open SystemDatabase", e)
            throw e
        }
    }

    @Provides
    fun providePatientDao(db: AppDatabase): PatientDao = db.patientDao()

    @Provides
    fun provideAppointmentDao(db: AppDatabase): AppointmentDao = db.appointmentDao()

    @Provides
    fun provideVisitDao(db: AppDatabase): VisitDao = db.visitDao()

    @Provides
    fun provideToothRecordDao(db: AppDatabase): ToothRecordDao = db.toothRecordDao()

    @Provides
    fun provideMediaDao(db: AppDatabase): MediaDao = db.mediaDao()

    @Provides
    fun provideLabOrderDao(db: AppDatabase): LabOrderDao = db.labOrderDao()

    @Provides
    fun provideMedicalReportDao(db: AppDatabase): MedicalReportDao = db.medicalReportDao()

    @Provides
    fun provideExpenseDao(db: AppDatabase): ExpenseDao = db.expenseDao()

    @Provides
    fun provideAuditLogDao(db: AppDatabase): AuditLogDao = db.auditLogDao()

    @Provides
    fun provideMemoDao(db: AppDatabase): MemoDao = db.memoDao()

    @Provides
    fun providePriceListDao(db: AppDatabase): PriceListDao = db.priceListDao()

    @Provides
    fun providePendingPushDao(db: AppDatabase): PendingPushDao = db.pendingPushDao()

    @Provides
    fun provideLedgerDao(db: AppDatabase): LedgerDao = db.ledgerDao()

    @Provides
    fun providePolicyDao(db: AppDatabase): PolicyDao = db.policyDao()

    @Provides
    fun provideNoteTemplateDao(db: AppDatabase): NoteTemplateDao = db.noteTemplateDao()

    @Provides
    fun provideTreatmentCaseDao(db: AppDatabase): TreatmentCaseDao = db.treatmentCaseDao()

    @Provides
    fun provideTreatmentRecommendationDao(db: AppDatabase): TreatmentRecommendationDao = db.treatmentRecommendationDao()

    @Provides
    fun provideClinicSettingsDao(db: AppDatabase): ClinicSettingsDao = db.clinicSettingsDao()

    @Provides
    fun provideLabOrderHistoryDao(db: AppDatabase): LabOrderHistoryDao = db.labOrderHistoryDao()

    @Provides
    fun provideLabOrderVisitDao(db: AppDatabase): LabOrderVisitDao = db.labOrderVisitDao()

    @Provides
    fun provideDrugDao(db: SystemDatabase): DrugDao = db.drugDao()

    @Provides
    fun provideMedicalHistoryMemoryDao(db: SystemDatabase): MedicalHistoryMemoryDao = db.medicalHistoryMemoryDao()

    @Provides
    fun providePatientAllergyDao(db: AppDatabase): PatientAllergyDao = db.patientAllergyDao()

    @Provides
    fun providePatientMedicationDao(db: AppDatabase): PatientMedicationDao = db.patientMedicationDao()

    @Provides
    fun providePatientConditionDao(db: AppDatabase): PatientConditionDao = db.patientConditionDao()

    @Provides
    fun providePatientRiskDao(db: AppDatabase): PatientRiskDao = db.patientRiskDao()

    @Provides
    fun providePatientSurgicalHistoryDao(db: AppDatabase): PatientSurgicalHistoryDao = db.patientSurgicalHistoryDao()

    @Provides
    fun provideSyncConflictDao(db: AppDatabase): SyncConflictDao = db.syncConflictDao()

    @Provides
    fun provideClinicDiagnosisCatalogDao(db: AppDatabase): ClinicDiagnosisCatalogDao = db.clinicDiagnosisCatalogDao()

    @Provides
    fun provideToothDiagnosisDao(db: AppDatabase): ToothDiagnosisDao = db.toothDiagnosisDao()

    @Provides
    fun provideDiagnosisProcedureLinkDao(db: AppDatabase): DiagnosisProcedureLinkDao = db.diagnosisProcedureLinkDao()
}
