package com.aoclinic.ui.screens

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import com.aoclinic.MainActivity
import com.aoclinic.R
import com.aoclinic.data.DatabaseKeyManager
import com.aoclinic.data.DatabaseVaultResolver
import com.aoclinic.data.db.AppDatabase
import com.aoclinic.data.db.CacheDecision
import com.aoclinic.data.db.DatabaseVersionCheck
import com.aoclinic.data.db.DatabaseVersionDecision

class SplashActivity : ComponentActivity() {
    companion object {
        const val PREF_NAME = "ao_clinic_vault_prefs"
        const val KEY_CONFIRMED_VERSION = "db_confirmed_version"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val vaultResolver = DatabaseVaultResolver(this)
        val dbName = vaultResolver.getDatabaseName()
        val dbFile = getDatabasePath(dbName)
        val prefs = getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val confirmedVersion = prefs.getInt(KEY_CONFIRMED_VERSION, 0)

        val cacheDecision = DatabaseVersionCheck.decideFromCache(
            cachedVersion = if (confirmedVersion > 0) confirmedVersion else null,
            fileExists = dbFile.exists(),
            expected = AppDatabase.CURRENT_VERSION
        )

        when (cacheDecision) {
            CacheDecision.OK -> {
                startMainActivity()
            }
            CacheDecision.FRESH -> {
                prefs.edit().putInt(KEY_CONFIRMED_VERSION, AppDatabase.CURRENT_VERSION).apply()
                startMainActivity()
            }
            CacheDecision.CHECK -> {
                try {
                    val passphrase = DatabaseKeyManager.getOrCreateKey(this)
                    val passphraseHex = "x'" + passphrase.joinToString("") { "%02x".format(it) } + "'"
                    val sqliteDb = net.sqlcipher.database.SQLiteDatabase.openDatabase(
                        dbFile.absolutePath,
                        passphraseHex,
                        null,
                        net.sqlcipher.database.SQLiteDatabase.OPEN_READONLY
                    )
                    val version = sqliteDb.version
                    sqliteDb.close()

                    val decision = DatabaseVersionCheck.decide(version, AppDatabase.CURRENT_VERSION)
                    when (decision) {
                        DatabaseVersionDecision.OK -> {
                            prefs.edit().putInt(KEY_CONFIRMED_VERSION, AppDatabase.CURRENT_VERSION).apply()
                            startMainActivity()
                        }
                        DatabaseVersionDecision.BELOW -> {
                            val errorMsg = getString(R.string.db_below_baseline_error, version)
                            vaultResolver.setLastMigrationError(errorMsg)
                            startErrorActivity(errorMsg)
                        }
                        DatabaseVersionDecision.ABOVE -> {
                            val errorMsg = getString(R.string.db_above_baseline_error, version)
                            vaultResolver.setLastMigrationError(errorMsg)
                            startErrorActivity(errorMsg)
                        }
                    }
                } catch (e: Exception) {
                    val errorMsg = getString(R.string.db_read_error)
                    vaultResolver.setLastMigrationError(errorMsg)
                    startErrorActivity(errorMsg)
                }
            }
        }
    }

    private fun startMainActivity() {
        val intent = Intent(this, MainActivity::class.java)
        startActivity(intent)
        finish()
    }

    private fun startErrorActivity(errorMsg: String) {
        val intent = Intent(this, DatabaseErrorActivity::class.java).apply {
            putExtra("ERROR_MESSAGE", errorMsg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        startActivity(intent)
        finish()
    }
}
