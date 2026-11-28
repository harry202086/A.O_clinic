package com.aoclinic.data

import android.content.Context
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DatabaseVaultResolver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val prefs by lazy {
        context.getSharedPreferences("ao_clinic_vault_prefs", Context.MODE_PRIVATE)
    }

    fun getActiveVault(): String? {
        return prefs.getString("active_vault", null)
    }

    fun setActiveVault(clinicId: String): Boolean {
        if (clinicId.isNotBlank()) {
            val success = prefs.edit().putString("active_vault", clinicId).commit()
            if (!success) Log.e("DatabaseVaultResolver", "Failed to commit active_vault preference")
            return success
        }
        return false
    }

    fun getDatabaseName(): String {
        val vault = getActiveVault()
        return if (!vault.isNullOrBlank()) {
            "ao_clinic_core_$vault.db"
        } else {
            "ao_clinic_core.db"
        }
    }

    fun getLastMigrationError(): String? {
        return prefs.getString("last_migration_error", null)
    }

    fun setLastMigrationError(errorMsg: String?): Boolean {
        val success = if (errorMsg == null) {
            prefs.edit().remove("last_migration_error").commit()
        } else {
            prefs.edit().putString("last_migration_error", errorMsg).commit()
        }
        if (!success) Log.e("DatabaseVaultResolver", "Failed to commit last_migration_error preference")
        return success
    }
}
