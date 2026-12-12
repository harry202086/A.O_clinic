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
            val isMigrationError = e is IllegalStateException || (e.message?.contains("migration", ignoreCase = true) == true)
            if (isMigrationError) {
                Log.e("DatabaseModule", "FATAL: Migration failure encountered. Refusing destructive recovery.", e)
                throw e
            }
            Log.e("DatabaseModule", "FAILED to open AppDatabase '$dbName'. Handling recovery.", e)
            
            val dbFile = context.getDatabasePath(dbName)
            val timestamp = System.currentTimeMillis()
            val corruptedFileName = "${dbFile.name}.corrupted_$timestamp"

            DatabaseKeyManager.handleRecovery(context, dbName)

            try {
                val prefs = context.getSharedPreferences("ao_clinic_secure_meta", Context.MODE_PRIVATE)
                prefs.edit()
                    .putLong("db_recovered_at", timestamp)
                    .putString("db_recovered_file", corruptedFileName)
                    .apply()
            } catch (ex: Exception) {
                Log.e("DatabaseModule", "Failed to record recovery metadata in prefs", ex)
            }

            Room.databaseBuilder(context, AppDatabase::class.java, dbName)
                .openHelperFactory(factory)
                .build()
        }
    }

    @Provides
    @Singleton
    fun provideSystemDatabase(@ApplicationContext context: Context): SystemDatabase {
        val passphrase = DatabaseKeyManager.getOrCreateKey(context)
        val factory = SupportFactory(passphrase, null, false)

        return Room.databaseBuilder(
                context,
                SystemDatabase::class.java,
                "ao_clinic_system.db"
            )
            .openHelperFactory(factory)
            .build()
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
