package com.aoclinic.di

import android.content.Context
import android.util.Log
import com.aoclinic.BuildConfig
import com.aoclinic.system.*
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.PersistentCacheSettings
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAuth(): FirebaseAuth {
        val auth = FirebaseAuth.getInstance()
        if (BuildConfig.DEBUG) {
            if (BuildConfig.FIREBASE_EMULATOR_HOST.isNotEmpty()) {
                try {
                    auth.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 9099)
                    Log.w("EMULATOR_MODE", "Auth+Firestore -> EMULATOR host=${BuildConfig.FIREBASE_EMULATOR_HOST}")
                } catch (e: Exception) {
                    Log.w("AppModule", "Could not set Auth emulator: ${e.message}")
                }
            } else {
                Log.w("EMULATOR_MODE", "CLOUD project=" + FirebaseApp.getInstance().options.projectId)
            }
        }
        return auth
    }

    @Provides
    @Singleton
    fun provideFirestore(): FirebaseFirestore {
        val firestore = FirebaseFirestore.getInstance()
        try {
            val settings = FirebaseFirestoreSettings.Builder()
                .setLocalCacheSettings(PersistentCacheSettings.newBuilder().build())
                .build()
            firestore.firestoreSettings = settings
        } catch (e: Exception) {
            Log.w("AppModule", "Could not set Firestore settings: ${e.message}")
        }
        if (BuildConfig.DEBUG && BuildConfig.FIREBASE_EMULATOR_HOST.isNotEmpty()) {
            try {
                firestore.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, 8080)
            } catch (e: Exception) {
                Log.w("AppModule", "Could not set Firestore emulator: ${e.message}")
            }
        }
        return firestore
    }


    @Provides
    @Singleton
    fun provideSessionManager(
        @ApplicationContext context: Context,
        auth: FirebaseAuth,
        db: FirebaseFirestore,
        vaultResolver: com.aoclinic.data.DatabaseVaultResolver,
        vaultMigrator: com.aoclinic.system.VaultMigrator
    ): SessionManager =
        SessionManager(context, auth, db, vaultResolver, vaultMigrator)

    @Provides
    @Singleton
    fun provideAuthManager(
        auth: FirebaseAuth,
        db: FirebaseFirestore,
        sessionManager: SessionManager,
        priceListRepository: com.aoclinic.data.repo.PriceListRepository
    ): AuthManager =
        AuthManager(auth, db, sessionManager, priceListRepository = priceListRepository)

    @Provides
    @Singleton
    fun provideMediaStoreManager(@ApplicationContext context: Context): MediaStoreManager = 
        MediaStoreManager(context)

    @Provides
    @Singleton
    fun provideSecurityManager(@ApplicationContext context: Context): SecurityManager = 
        SecurityManager(context)

    @Provides
    @Singleton
    fun provideNetworkMonitor(@ApplicationContext context: Context): NetworkMonitor = 
        NetworkMonitor(context)

    @Provides
    @Singleton
    fun provideCommunicationManager(@ApplicationContext context: Context): CommunicationManager = 
        CommunicationManager(context)

    @Provides
    @Singleton
    fun provideReportExporter(
        @ApplicationContext context: Context,
        reportExportManager: ReportExportManager
    ): ReportExporter = ReportExporter(context, reportExportManager)

    @Provides
    @Singleton
    fun provideClockProvider(): ClockProvider = SystemClockProvider()
}
