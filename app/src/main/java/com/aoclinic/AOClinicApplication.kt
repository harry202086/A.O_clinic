package com.aoclinic

import android.app.Application
import android.provider.Settings
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import net.sqlcipher.database.SQLiteDatabase
import dagger.hilt.android.HiltAndroidApp
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.aoclinic.system.AuthManager
import com.aoclinic.system.SyncManager
import com.aoclinic.system.MediaStoreManager
import com.aoclinic.BuildConfig
import javax.inject.Inject

@HiltAndroidApp
class AOClinicApplication : Application(), Configuration.Provider {

    @Inject lateinit var authManager: AuthManager
    @Inject lateinit var syncManager: SyncManager
    @Inject lateinit var mediaManager: MediaStoreManager
    @Inject lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        net.sqlcipher.database.SQLiteDatabase.loadLibs(base)
    }

    override fun onCreate() {
        super.onCreate()

        val vaultResolver = com.aoclinic.data.DatabaseVaultResolver(this)
        val dbName = vaultResolver.getDatabaseName()
        val dbFile = getDatabasePath(dbName)
        if (dbFile.exists()) {
            try {
                val passphrase = com.aoclinic.data.DatabaseKeyManager.getOrCreateKey(this)
                val passphraseHex = "x'" + passphrase.joinToString("") { "%02x".format(it) } + "'"
                val sqliteDb = net.sqlcipher.database.SQLiteDatabase.openDatabase(
                    dbFile.absolutePath,
                    passphraseHex,
                    null,
                    net.sqlcipher.database.SQLiteDatabase.OPEN_READONLY
                )
                val version = sqliteDb.version
                sqliteDb.close()
                val decision = com.aoclinic.data.db.DatabaseVersionCheck.decide(version, com.aoclinic.data.db.AppDatabase.CURRENT_VERSION)
                if (decision != com.aoclinic.data.db.DatabaseVersionDecision.OK) {
                    val errorMsg = getString(R.string.db_below_baseline_error, version)
                    vaultResolver.setLastMigrationError(errorMsg)
                    val intent = android.content.Intent(this, com.aoclinic.ui.screens.DatabaseErrorActivity::class.java).apply {
                        putExtra("ERROR_MESSAGE", errorMsg)
                        addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    }
                    startActivity(intent)
                    return
                }
            } catch (e: Exception) {
                android.util.Log.e("AOClinicApplication", "Failed to check database version", e)
            }
        }
        
        // Ensure Firebase is initialized before other components
        FirebaseApp.initializeApp(this)

        // Configuration and Startup logic migrated from AppGraph.init
        syncManager.deviceId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "emulator_or_unknown"
        authManager.startProfileSync(mediaManager)
        syncManager.startRealtimeSync()
        com.aoclinic.system.SyncWorker.enqueue(this)
        com.aoclinic.system.SyncWorker.enqueuePeriodic(this)

        // تفعيل App Check لضمان أمان البيانات
        val firebaseAppCheck = FirebaseAppCheck.getInstance()
        
        if (BuildConfig.DEBUG && BuildConfig.FIREBASE_EMULATOR_HOST.isNotEmpty()) {
            // Skip App Check when using emulators
        } else if (BuildConfig.DEBUG) {
            firebaseAppCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
        } else {
            firebaseAppCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
        }
    }
}
